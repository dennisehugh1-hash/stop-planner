package com.gridrestore.app.domain

/**
 * 端侧启发式多点顺序优化（最近邻种子 + 2-opt/relocate）。
 * 主模式：用户三档优先级加权；全为「普通优先级」时退化为路程最短。
 * 电网情景仅在设置开启时叠加 GRID_SPEC。
 */
class RouteOptimizer(
    private val weights: EngineeringWeights = EngineeringWeights(),
) {
    fun optimize(
        origin: LatLng,
        stops: List<Stop>,
        settings: AppSettings,
        nowEpochMs: Long,
        durationMatrixMin: Array<DoubleArray>? = null,
    ): RoutePlan {
        val grid = settings.enableGridScenario
        val pool = stops.filter { isRoutable(it, grid) }
        val usedLive = durationMatrixMin != null
        val anyElevated = pool.any { it.priority != StopPriority.NORMAL }
        val gridWeighted = grid && (settings.enableFaultSeverityWeight || settings.enableCustomerPriorityWeight)
        val objective = when {
            gridWeighted -> OptimizeObjective.GRID_SPEC
            anyElevated -> OptimizeObjective.USER_PRIORITY
            else -> OptimizeObjective.DISTANCE
        }

        fun travel(fromIdx: Int, toStop: Stop, fromPoint: LatLng): Pair<Double, Double> {
            if (durationMatrixMin != null) {
                val i = fromIdx + 1
                val j = pool.indexOfFirst { it.id == toStop.id } + 1
                if (i in durationMatrixMin.indices && j in durationMatrixMin[i].indices) {
                    val min = durationMatrixMin[i][j]
                    val km = roadKm(fromPoint, LatLng(toStop.lat, toStop.lng), weights.roadFactor)
                    return km to min
                }
            }
            val to = LatLng(toStop.lat, toStop.lng)
            return roadKm(fromPoint, to, weights.roadFactor) to
                travelMinApprox(fromPoint, to, toStop.areaType, weights)
        }

        fun parts(s: Stop) = priorityParts(
            s, nowEpochMs, weights,
            settings.enableFaultSeverityWeight && grid,
            settings.enableCustomerPriorityWeight && grid,
        )

        fun scoreOrder(order: List<Int>): Double {
            var clock = 0.0
            var cost = 0.0
            var prev = origin
            var prevIdx = -1
            for (index in order) {
                val stop = pool[index]
                val (km, tmin) = travel(prevIdx, stop, prev)
                clock += tmin
                when (objective) {
                    OptimizeObjective.DISTANCE -> cost += km
                    OptimizeObjective.USER_PRIORITY -> {
                        val up = weights.userPriorityScore(stop.priority)
                        cost += km + clock * (up / 100.0) * weights.userPriorityArrivalCoef
                    }
                    OptimizeObjective.GRID_SPEC -> {
                        val sla = StatutorySla.minutesFor(stop.areaType)
                        val elapsed = elapsedMinutesSinceAccepted(stop, nowEpochMs)
                        val late = (clock - (sla - elapsed)).coerceAtLeast(0.0)
                        val p = parts(stop)
                        val up = weights.userPriorityScore(stop.priority)
                        cost += tmin * 60.0 + p.lambdaLate * late * 60.0 +
                            clock * (up / 100.0) * weights.userPriorityArrivalCoef * 30.0
                    }
                }
                clock += stop.serviceMinutes
                prev = LatLng(stop.lat, stop.lng)
                prevIdx = index
            }
            return cost
        }

        fun twoOpt(order: List<Int>, i: Int, k: Int): List<Int> {
            val next = order.toMutableList()
            var a = i; var b = k
            while (a < b) {
                val t = next[a]; next[a] = next[b]; next[b] = t; a++; b--
            }
            return next
        }

        fun relocate(order: List<Int>, from: Int, to: Int): List<Int> {
            val next = order.toMutableList()
            val item = next.removeAt(from)
            next.add(to, item)
            return next
        }

        fun localSearch(seed: List<Int>): List<Int> {
            var cur = seed
            var curScore = scoreOrder(cur)
            val n = cur.size
            repeat(24) {
                var best = cur
                var bestScore = curScore
                for (i in 0 until n) for (k in i + 1 until n) {
                    val next = twoOpt(cur, i, k)
                    val s = scoreOrder(next)
                    if (s < bestScore - 1e-9) { best = next; bestScore = s }
                }
                for (from in 0 until n) for (to in 0 until n) {
                    if (to == from) continue
                    val next = relocate(cur, from, to)
                    val s = scoreOrder(next)
                    if (s < bestScore - 1e-9) { best = next; bestScore = s }
                }
                if (bestScore >= curScore - 1e-9) return cur
                cur = best; curScore = bestScore
            }
            return cur
        }

        fun seedNearest(): List<Int> {
            val left = pool.indices.toMutableList()
            val order = mutableListOf<Int>()
            var prev = origin
            var prevIdx = -1
            while (left.isNotEmpty()) {
                var bestAt = 0
                var bestKm = Double.POSITIVE_INFINITY
                for (i in left.indices) {
                    val idx = left[i]
                    val (km, _) = travel(prevIdx, pool[idx], prev)
                    if (km < bestKm) { bestKm = km; bestAt = i }
                }
                val picked = left.removeAt(bestAt)
                order.add(picked)
                prev = LatLng(pool[picked].lat, pool[picked].lng)
                prevIdx = picked
            }
            return order
        }

        fun seedByUserPriority(): List<Int> {
            val tiers = listOf(StopPriority.HIGHEST, StopPriority.URGENT, StopPriority.NORMAL)
            val order = mutableListOf<Int>()
            var prev = origin
            var prevIdx = -1
            for (tier in tiers) {
                val left = pool.indices.filter { pool[it].priority == tier && it !in order }.toMutableList()
                while (left.isNotEmpty()) {
                    var bestAt = 0
                    var bestKm = Double.POSITIVE_INFINITY
                    for (i in left.indices) {
                        val idx = left[i]
                        val (km, _) = travel(prevIdx, pool[idx], prev)
                        if (km < bestKm) { bestKm = km; bestAt = i }
                    }
                    val picked = left.removeAt(bestAt)
                    order.add(picked)
                    prev = LatLng(pool[picked].lat, pool[picked].lng)
                    prevIdx = picked
                }
            }
            return order
        }

        val seeds = when (objective) {
            OptimizeObjective.DISTANCE -> listOf(seedNearest())
            else -> listOf(seedByUserPriority(), seedNearest())
        }
        var best = seeds.first()
        var bestScore = scoreOrder(best)
        for (seed in seeds) {
            val improved = localSearch(seed)
            val value = scoreOrder(improved)
            if (value < bestScore - 1e-9) { best = improved; bestScore = value }
        }

        val legs = mutableListOf<RouteLeg>()
        var clock = 0.0
        var totalKm = 0.0
        var prev = origin
        var prevIdx = -1
        var breaches = 0
        for (index in best) {
            val stop = pool[index]
            val (km, tmin) = travel(prevIdx, stop, prev)
            clock += tmin
            totalKm += km
            val sla = StatutorySla.minutesFor(stop.areaType)
            val elapsed = elapsedMinutesSinceAccepted(stop, nowEpochMs)
            val slack = sla - elapsed - clock
            if (grid && slack < 0) breaches++
            val score = when (objective) {
                OptimizeObjective.USER_PRIORITY, OptimizeObjective.DISTANCE ->
                    weights.userPriorityScore(stop.priority)
                OptimizeObjective.GRID_SPEC -> parts(stop).P + weights.userPriorityScore(stop.priority)
            }
            legs += RouteLeg(
                stop = stop.copy(plannedSeq = legs.size + 1),
                travelKm = km,
                travelMin = tmin,
                arriveMin = clock,
                slaMin = sla,
                slackMin = slack,
                breached = grid && slack < 0,
                priorityScore = score,
            )
            clock += stop.serviceMinutes
            prev = LatLng(stop.lat, stop.lng)
            prevIdx = index
        }

        val note = if (usedLive) {
            "距离/时间来自地图驾车矩阵（用户配置 Key）"
        } else {
            "近似距离（非实时路况）；日常使用无需地图 Key"
        }

        return RoutePlan(objective, legs, totalKm, breaches, bestScore, usedLive, note)
    }
}
