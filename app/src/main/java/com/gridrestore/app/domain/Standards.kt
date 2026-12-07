package com.gridrestore.app.domain

object StatutorySla {
    const val URBAN_MINUTES = 45
    const val RURAL_MINUTES = 90
    const val REMOTE_MINUTES = 120

    fun minutesFor(area: AreaType): Int = when (area) {
        AreaType.URBAN -> URBAN_MINUTES
        AreaType.RURAL -> RURAL_MINUTES
        AreaType.REMOTE -> REMOTE_MINUTES
    }
}

object EvidenceNotes {
    const val LAYER_A = "层A：国家标准/行政法规公开文本（仅电网情景引用时限与分级名称）"
    const val LAYER_B = "层B：企业公开服务口径或地方办法"
    const val LAYER_C = "层C：工程实现参数（含用户三档优先级分值），可配置，非国标分数"
}

fun isRoutable(stop: Stop, gridScenario: Boolean): Boolean {
    if (!gridScenario) return true
    if (stop.ownershipScope == OwnershipScope.CUSTOMER_INTERNAL) return false
    if (stop.outageCategory == OutageCategory.PLANNED) return false
    return true
}

fun elapsedMinutesSinceAccepted(stop: Stop, nowEpochMs: Long): Double {
    val accepted = stop.acceptedAtEpochMs ?: return 0.0
    return ((nowEpochMs - accepted).coerceAtLeast(0L)) / 60_000.0
}

fun userScore(stop: Stop, weights: EngineeringWeights, enableCustomerPriority: Boolean): Double {
    if (!enableCustomerPriority) return 0.0
    if (!stop.inOfficialList) return 0.0
    return when (stop.importantUserGrade) {
        ImportantUserGrade.SPECIAL -> weights.uSpecial
        ImportantUserGrade.CLASS_I -> weights.uClassI
        ImportantUserGrade.CLASS_II -> weights.uClassIi
        ImportantUserGrade.TEMPORARY -> weights.uTemporary
        ImportantUserGrade.NONE -> 0.0
    }
}

fun remainRatio(elapsedMin: Double, slaMin: Int): Double {
    if (slaMin <= 0) return 0.0
    return ((slaMin - elapsedMin) / slaMin).coerceIn(-1.0, 2.0)
}

fun timePressure(ratio: Double, backup: BackupPowerStatus, weights: EngineeringWeights): Double {
    var score = when {
        ratio <= 0 -> weights.tOverdue
        ratio <= 0.25 -> weights.tQuarter
        ratio <= 0.5 -> weights.tHalf
        ratio <= 0.75 -> weights.tThreeQuarters
        else -> weights.tFresh
    }
    if (backup == BackupPowerStatus.AVAILABLE) score *= weights.availablePowerFactor
    return score
}

fun priorityParts(
    stop: Stop,
    nowEpochMs: Long,
    weights: EngineeringWeights,
    enableFaultSeverity: Boolean,
    enableCustomerPriority: Boolean,
): PriorityParts {
    val sla = StatutorySla.minutesFor(stop.areaType)
    val elapsed = elapsedMinutesSinceAccepted(stop, nowEpochMs)
    val ratio = remainRatio(elapsed, sla)
    val U = userScore(stop, weights, enableCustomerPriority)
    val E = if (enableFaultSeverity) {
        when (stop.repairUrgency) {
            RepairUrgency.URGENT -> weights.eUrgent
            RepairUrgency.NORMAL -> weights.eNormal
        }
    } else 0.0
    val T = if (enableFaultSeverity) timePressure(ratio, stop.selfEmergencyPowerStatus, weights) else 0.0
    val A = if (enableFaultSeverity) {
        when (stop.safetyAccidentFlag) {
            SafetyAccidentFlag.CONFIRMED -> weights.aConfirmed
            SafetyAccidentFlag.SUSPECTED -> weights.aSuspected
            else -> 0.0
        }
    } else 0.0
    val P = U + E + T + A
    val lambdaLate = weights.lambdaLateBase + U / weights.lambdaLateUDiv
    return PriorityParts(U, E, T, A, P, ratio, lambdaLate)
}

fun vroomPriority(p: Double): Int = kotlin.math.round(p).toInt().coerceIn(0, 100)
