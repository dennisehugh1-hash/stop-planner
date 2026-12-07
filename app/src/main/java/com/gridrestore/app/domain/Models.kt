package com.gridrestore.app.domain

/** 用户自选优先级（主产品三档，文案固定）。 */
enum class StopPriority(val label: String) {
    HIGHEST("最高优先级"),
    URGENT("紧急情况"),
    NORMAL("普通优先级");

    companion object {
        fun fromLabelOrDefault(raw: String?): StopPriority {
            val s = raw?.trim().orEmpty()
            if (s.isEmpty()) return NORMAL
            return entries.firstOrNull {
                it.label == s ||
                    it.name.equals(s, true) ||
                    s in aliases(it)
            } ?: NORMAL
        }

        private fun aliases(p: StopPriority): Set<String> = when (p) {
            HIGHEST -> setOf("最高", "高", "highest", "high", "P0", "1")
            URGENT -> setOf("紧急", "urgent", "emergency", "P1", "2")
            NORMAL -> setOf("普通", "正常", "normal", "P2", "3", "一般")
        }
    }
}

enum class AreaType { URBAN, RURAL, REMOTE }
enum class RepairUrgency { URGENT, NORMAL }
enum class ImportantUserGrade { SPECIAL, CLASS_I, CLASS_II, TEMPORARY, NONE }
enum class SafetyAccidentFlag { NO, SUSPECTED, CONFIRMED, NA }
enum class OwnershipScope { UTILITY, CUSTOMER_INTERNAL, UNKNOWN }
enum class OutageCategory { FAULT, PLANNED, TEMP_OUTAGE, USER_ILLEGAL, UNKNOWN }
enum class BackupPowerStatus { AVAILABLE, FAILED, UNKNOWN, NA }
enum class HospitalLevel { TERTIARY, SECONDARY, PRIMARY, UNKNOWN, NA }
enum class VoltageClass { LV, HV, UNKNOWN }
enum class NavStatus { PENDING, EN_ROUTE, ARRIVED, COMPLETED, CANCELLED, SKIPPED }
enum class CoordSystem { GCJ02, BD09, WGS84 }
enum class OptimizeObjective { DISTANCE, USER_PRIORITY, GRID_SPEC }
enum class DefaultNavApp { AMAP, BAIDU, TENCENT, SYSTEM }

data class LatLng(val lat: Double, val lng: Double)

/**
 * 停靠点。主流程字段：名称、地址、坐标、备注、用户优先级。
 * 电网扩展字段仅在设置中开启「电网情景」时使用，不出现在主列表列。
 */
data class Stop(
    val id: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val notes: String = "",
    val phone: String = "",
    val priority: StopPriority = StopPriority.NORMAL,
    val coordSystem: CoordSystem = CoordSystem.GCJ02,
    // —— 以下为可选电网情景（默认不展示）——
    val workOrderId: String = id,
    val acceptedAtEpochMs: Long? = null,
    val ownershipScope: OwnershipScope = OwnershipScope.UTILITY,
    val areaType: AreaType = AreaType.URBAN,
    val outageCategory: OutageCategory = OutageCategory.FAULT,
    val repairUrgency: RepairUrgency = RepairUrgency.NORMAL,
    val safetyAccidentFlag: SafetyAccidentFlag = SafetyAccidentFlag.NO,
    val isImportantUser: Boolean = false,
    val importantUserGrade: ImportantUserGrade = ImportantUserGrade.NONE,
    val inOfficialList: Boolean = false,
    val importantUserListId: String = "",
    val hospitalLevel: HospitalLevel = HospitalLevel.NA,
    val selfEmergencyPowerStatus: BackupPowerStatus = BackupPowerStatus.NA,
    val voltageClass: VoltageClass = VoltageClass.UNKNOWN,
    val serviceMinutes: Int = 15,
    val navStatus: NavStatus = NavStatus.PENDING,
    val plannedSeq: Int? = null,
)

data class PriorityParts(
    val U: Double,
    val E: Double,
    val T: Double,
    val AAcc: Double,
    val P: Double,
    val remainRatio: Double,
    val lambdaLate: Double,
)

data class RouteLeg(
    val stop: Stop,
    val travelKm: Double,
    val travelMin: Double,
    val arriveMin: Double,
    val slaMin: Int,
    val slackMin: Double,
    val breached: Boolean,
    val priorityScore: Double,
)

data class RoutePlan(
    val objective: OptimizeObjective,
    val legs: List<RouteLeg>,
    val totalKm: Double,
    val breaches: Int,
    val cost: Double,
    val usedLiveMatrix: Boolean,
    val distanceNote: String,
)

data class AppSettings(
    val defaultNavApp: DefaultNavApp = DefaultNavApp.AMAP,
    val avoidCongestion: Boolean = false,
    val amapWebKey: String = "",
    val returnToStart: Boolean = false,
    /** 次要：开启后优化器叠加国标/名录电网加权（默认关，主列表不展示相关列）。 */
    val enableGridScenario: Boolean = false,
    val enableFaultSeverityWeight: Boolean = false,
    val enableCustomerPriorityWeight: Boolean = false,
)

/**
 * 工程参数（可配置），不是国家标准分数。
 * userPriority* 用于主产品三档加权。
 */
data class EngineeringWeights(
    val note: String = "工程参数，不是国家标准分数",
    val userPriorityHighest: Double = 100.0,
    val userPriorityUrgent: Double = 55.0,
    val userPriorityNormal: Double = 0.0,
    /** 到达时刻 × 用户优先级分 的系数，越大越倾向先去高优先级。 */
    val userPriorityArrivalCoef: Double = 1.0,
    val uSpecial: Double = 100.0,
    val uClassI: Double = 80.0,
    val uClassIi: Double = 50.0,
    val uTemporary: Double = 40.0,
    val eUrgent: Double = 40.0,
    val eNormal: Double = 10.0,
    val tOverdue: Double = 50.0,
    val tQuarter: Double = 40.0,
    val tHalf: Double = 25.0,
    val tThreeQuarters: Double = 12.0,
    val tFresh: Double = 0.0,
    val aConfirmed: Double = 60.0,
    val aSuspected: Double = 30.0,
    val lambdaLateBase: Double = 5.0,
    val lambdaLateUDiv: Double = 20.0,
    val availablePowerFactor: Double = 0.5,
    val roadFactor: Double = 1.35,
    val urbanSpeedKmh: Double = 26.0,
    val ruralSpeedKmh: Double = 42.0,
    val remoteSpeedKmh: Double = 34.0,
)

fun EngineeringWeights.userPriorityScore(p: StopPriority): Double = when (p) {
    StopPriority.HIGHEST -> userPriorityHighest
    StopPriority.URGENT -> userPriorityUrgent
    StopPriority.NORMAL -> userPriorityNormal
}
