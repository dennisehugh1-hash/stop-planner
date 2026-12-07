package com.gridrestore.app.data

import com.gridrestore.app.domain.AreaType
import com.gridrestore.app.domain.HospitalLevel
import com.gridrestore.app.domain.ImportantUserGrade
import com.gridrestore.app.domain.RepairUrgency
import com.gridrestore.app.domain.SafetyAccidentFlag
import com.gridrestore.app.domain.Stop

object SampleData {
    /** 演示用杭州附近坐标（GCJ-02 近似），仅供算法验收，非真实工单。 */
    fun demoStops(now: Long = System.currentTimeMillis()): List<Stop> {
        fun ago(min: Int) = now - min * 60_000L
        return listOf(
            Stop(
                id = "H-001",
                name = "名录一级·三级医院（演示）",
                address = "杭州市西湖区文一路演示地址",
                lat = 30.2895,
                lng = 120.1265,
                notes = "影响重要客户可靠供电",
                acceptedAtEpochMs = ago(35),
                areaType = AreaType.URBAN,
                repairUrgency = RepairUrgency.URGENT,
                inOfficialList = true,
                isImportantUser = true,
                importantUserGrade = ImportantUserGrade.CLASS_I,
                importantUserListId = "DEMO-LIST-1",
                hospitalLevel = HospitalLevel.TERTIARY,
                safetyAccidentFlag = SafetyAccidentFlag.NO,
                serviceMinutes = 45,
            ),
            Stop(
                id = "N-001",
                name = "普通居民报修（演示）",
                address = "杭州市拱墅区莫干山路演示地址",
                lat = 30.3120,
                lng = 120.1250,
                notes = "一般低压停电",
                acceptedAtEpochMs = ago(5),
                areaType = AreaType.URBAN,
                repairUrgency = RepairUrgency.NORMAL,
                inOfficialList = false,
                importantUserGrade = ImportantUserGrade.NONE,
                hospitalLevel = HospitalLevel.NA,
                serviceMinutes = 30,
            ),
            Stop(
                id = "HOSP-UNLISTED",
                name = "未入名录医院（演示）",
                address = "杭州市余杭区演示医院",
                lat = 30.2760,
                lng = 120.0200,
                notes = "hospital_level=tertiary 但未入名录，U 必须为 0",
                acceptedAtEpochMs = ago(10),
                areaType = AreaType.URBAN,
                repairUrgency = RepairUrgency.NORMAL,
                inOfficialList = false,
                importantUserGrade = ImportantUserGrade.CLASS_I, // 手填无效
                hospitalLevel = HospitalLevel.TERTIARY,
                serviceMinutes = 40,
            ),
            Stop(
                id = "R-001",
                name = "农村台区故障（演示）",
                address = "杭州市临安区演示村",
                lat = 30.2330,
                lng = 119.7200,
                acceptedAtEpochMs = ago(40),
                areaType = AreaType.RURAL,
                repairUrgency = RepairUrgency.URGENT,
                inOfficialList = false,
                serviceMinutes = 60,
            ),
            Stop(
                id = "INTERNAL",
                name = "用户内部故障（应排除）",
                address = "客户配电室",
                lat = 30.3000,
                lng = 120.1500,
                acceptedAtEpochMs = ago(2),
                ownershipScope = com.gridrestore.app.domain.OwnershipScope.CUSTOMER_INTERNAL,
                repairUrgency = RepairUrgency.URGENT,
            ),
        )
    }

    const val SAMPLE_CSV = """work_order_id,nav_display_name,address_text,lon,lat,area_type,repair_urgency,in_official_list,important_user_grade,hospital_level,ownership_scope,accepted_at,symptom
H-001,名录一级·三级医院（演示）,杭州市西湖区文一路演示地址,120.1265,30.2895,urban,urgent,true,class_i,tertiary,utility,2026-12-07T16:28:00+08:00,影响重要客户
N-001,普通居民报修（演示）,杭州市拱墅区莫干山路演示地址,120.1250,30.3120,urban,normal,false,none,na,utility,2026-12-07T16:58:00+08:00,一般低压停电
HOSP-UNLISTED,未入名录医院（演示）,杭州市余杭区演示医院,120.0200,30.2760,urban,normal,false,class_i,tertiary,utility,2026-12-07T16:53:00+08:00,未入名录不得加权
R-001,农村台区故障（演示）,杭州市临安区演示村,119.7200,30.2330,rural,urgent,false,none,na,utility,2026-12-07T16:23:00+08:00,农村紧急
INTERNAL,用户内部故障,客户配电室,120.1500,30.3000,urban,urgent,false,none,na,customer_internal,2026-12-07T17:01:00+08:00,应分流告知
"""
}
