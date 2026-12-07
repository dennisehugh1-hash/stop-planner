package com.gridrestore.app.domain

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
enum class OptimizeObjective { DISTANCE, SPEC_WEIGHTED }
enum class DefaultNavApp { AMAP, BAIDU, TENCENT, SYSTEM }

data class LatLng(val lat: Double, val lng: Double)

/**
 * 停靠点 / 故障工单统一模型。
 * 重要用户等级仅在 inOfficialList=true 时参与 U 分；医院等次不自动等于国标等级。
 */
data class Stop(
    val id: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val notes: String = "",
    val phone: String = "",
    val coordSystem: CoordSystem = CoordSystem.GCJ02,
    // 故障表扩展（普通多点模式可留默认）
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
    val serviceMinutes: Int = 30,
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
    val priority: Double,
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
    /** 加权开关 A：故障等级 / 紧急度 / SLA / 事故附加 */
    val enableFaultSeverityWeight: Boolean = false,
    /** 加权开关 B：客户优先级（名录重要用户） */
    val enableCustomerPriorityWeight: Boolean = false,
    val amapWebKey: String = "",
    val returnToStart: Boolean = false,
)

/** 工程参数（层 C），不是国家标准分数。 */
data class EngineeringWeights(
    val note: String = "工程参数，不是国家标准分数",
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
