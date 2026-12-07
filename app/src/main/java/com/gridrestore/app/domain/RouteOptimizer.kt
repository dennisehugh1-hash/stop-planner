package com.gridrestore.app.domain

/**
 * 端侧启发式多点顺序优化（最近邻种子 + 2-opt/relocate 局部搜索）。
 * 未嵌入 OR-Tools（Android 打包成本高）；生产可用后端 OR-Tools/VROOM + 高德矩阵替换本模块。
 * 无地图 Key 时使用标注为近似的 haversine×路网系数耗时，绝不宣称实时路况。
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
        val pool = stops.filter(::isRoutable)
        val usedLive = durationMatrixMin != null
        val objective = if (settings.enableFaultSeverityWeight || settings.enableCustomerPriorityWeight) {
            OptimizeObjective.SPEC_WEIGHTED
        } else {
            OptimizeObjective.DISTANCE
        }

        fun travel(fromIdx: Int, toStop: Stop, fromPoint: LatLng): Pair<Double, Double> {
            // fromIdx: -1 = origin; else index in pool for matrix lookup if provided
            if (durationMatrixMin != null) {
                val i = fromIdx + 1 // row 0 = origin
                val j = pool.indexOf(toStop) + 1
                if (i in durationMatrixMin.indices && j in durationMatrixMin[i].indices) {
                    val min = durationMatrixMin[i][j]
                    val km = roadKm(fromPoint, LatLng(toStop.lat, toStop.lng), weights.roadFactor)
                    return km to min
                }
            }
            val to = LatLng(toStop.lat, toStop.lng)
            val km = roadKm(fromPoint, to, weights.roadFactor)
            val min = travelMinApprox(fromPoint, to, toStop.areaType, weights)
            return km to min
        }

        fun parts(s: Stop) = priorityParts(
            s, nowEpochMs, weights,
            settings.enableFaultSeverityWeight,
            settings.enableCustomerPriorityWeight,
        )

        fun specCost(travelMinValue: Double, lateMin: Double, lambdaLate: Double): Double =
            travelMinValue * 60.0 + lambdaLate * lateMin * 60.0

        fun scoreOrder(order: List<Int>): Double {
            var clock = 0.0
            var cost = 0.0
            var prev = origin
            var prevIdx = -1
            for (index in order) {
                val stop = pool[index]
                val (km, tmin) = travel(prevIdx, stop, prev)
                clock += tmin
                if (objective == OptimizeObjective.DISTANCE) {
                    cost += km
                } else {
                    val sla = StatutorySla.minutesFor(stop.areaType)
                    val elapsed = elapsedMinutesSinceAccepted(stop, nowEpochMs)
                    val remain = sla - elapsed
                    val late = (clock - remain).coerceAtLeast(0.0)
                    cost += specCost(tmin, late, parts(stop).lambdaLate)
                }
                clock += stop.serviceMinutes
                prev = LatLng(stop.lat, stop.lng)
                prevIdx = index
            }
            return cost
        }

        fun twoOpt(order: List<Int>, i: Int, k: Int): List<Int> {
            val next = order.toMutableList()
            var a = i
            var b = k
            while (a < b) {
                val tmp = next[a]
                next[a] = next[b]
                next[b] = tmp
                a++; b--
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
                cur = best
                curScore = bestScore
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

        fun seedSpec(): List<Int> {
            val left = pool.indices.toMutableSet()
            val order = mutableListOf<Int>()
            var prev = origin
            var prevIdx = -1
            var clock = 0.0
            while (left.isNotEmpty()) {
                var best = -1
                var bestKey = Double.POSITIVE_INFINITY
                for (index in left) {
                    val stop = pool[index]
                    val (_, tmin) = travel(prevIdx, stop, prev)
                    val arrive = clock + tmin
                    val sla = StatutorySla.minutesFor(stop.areaType)
                    val elapsed = elapsedMinutesSinceAccepted(stop, nowEpochMs)
                    val remain = sla - elapsed
                    val late = (arrive - remain).coerceAtLeast(0.0)
                    val key = specCost(tmin, late, parts(stop).lambdaLate)
                    if (key < bestKey) { bestKey = key; best = index }
                }
                if (best < 0) break
                left.remove(best)
                order.add(best)
                val stop = pool[best]
                val (_, tmin) = travel(prevIdx, stop, prev)
                clock += tmin + stop.serviceMinutes
                prev = LatLng(stop.lat, stop.lng)
                prevIdx = best
            }
            return order
        }

        val seeds = if (objective == OptimizeObjective.DISTANCE) {
            listOf(seedNearest())
        } else {
            listOf(seedSpec(), seedNearest())
        }
        var best = seeds.first()
        var bestScore = scoreOrder(best)
        for (seed in seeds) {
            val improved = localSearch(seed)
            val value = scoreOrder(improved)
            if (value < bestScore - 1e-9) {
                best = improved
                bestScore = value
            }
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
            if (slack < 0) breaches++
            legs += RouteLeg(
                stop = stop.copy(plannedSeq = legs.size + 1, navStatus = NavStatus.PENDING),
                travelKm = km,
                travelMin = tmin,
                arriveMin = clock,
                slaMin = sla,
                slackMin = slack,
                breached = slack < 0,
                priority = parts(stop).P,
            )
            clock += stop.serviceMinutes
            prev = LatLng(stop.lat, stop.lng)
            prevIdx = index
        }

        val note = if (usedLive) {
            "距离/时间来自地图驾车矩阵（用户配置 Key）"
        } else {
            "近似距离（haversine×路网系数），非实时路况；配置高德 Web Key 后可切换矩阵"
        }

        return RoutePlan(
            objective = objective,
            legs = legs,
            totalKm = totalKm,
            breaches = breaches,
            cost = bestScore,
            usedLiveMatrix = usedLive,
            distanceNote = note,
        )
    }
}
