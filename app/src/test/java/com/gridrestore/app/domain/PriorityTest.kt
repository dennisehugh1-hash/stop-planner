package com.gridrestore.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PriorityTest {
    private val weights = EngineeringWeights()
    private val now = 1_000_000_000_000L

    @Test
    fun hospitalNotOnListGetsZeroU() {
        val stop = Stop(
            id = "x",
            name = "未入名录医院",
            address = "a",
            lat = 30.0,
            lng = 120.0,
            inOfficialList = false,
            importantUserGrade = ImportantUserGrade.CLASS_I,
            hospitalLevel = HospitalLevel.TERTIARY,
            acceptedAtEpochMs = now - 10 * 60_000L,
        )
        val p = priorityParts(stop, now, weights, enableFaultSeverity = true, enableCustomerPriority = true)
        assertEquals(0.0, p.U, 1e-9)
    }

    @Test
    fun listedClassIHospitalUrgentNearSlaHasHighP() {
        // 已耗时 35 分钟，城区 45 → r≈0.22 → T=40；U=80；E=40 → P=160
        val stop = Stop(
            id = "h",
            name = "名录医院",
            address = "a",
            lat = 30.0,
            lng = 120.0,
            areaType = AreaType.URBAN,
            inOfficialList = true,
            importantUserGrade = ImportantUserGrade.CLASS_I,
            hospitalLevel = HospitalLevel.TERTIARY,
            repairUrgency = RepairUrgency.URGENT,
            acceptedAtEpochMs = now - 35 * 60_000L,
        )
        val p = priorityParts(stop, now, weights, enableFaultSeverity = true, enableCustomerPriority = true)
        assertEquals(80.0, p.U, 1e-9)
        assertEquals(40.0, p.E, 1e-9)
        assertEquals(40.0, p.T, 1e-9)
        assertEquals(160.0, p.P, 1e-9)
        assertEquals(100, vroomPriority(p.P))
    }

    @Test
    fun plainResidentLowP() {
        val stop = Stop(
            id = "n",
            name = "居民",
            address = "a",
            lat = 30.0,
            lng = 120.0,
            repairUrgency = RepairUrgency.NORMAL,
            acceptedAtEpochMs = now - 1 * 60_000L,
            inOfficialList = false,
        )
        val p = priorityParts(stop, now, weights, enableFaultSeverity = true, enableCustomerPriority = true)
        assertEquals(0.0, p.U, 1e-9)
        assertEquals(10.0, p.E, 1e-9)
        assertEquals(0.0, p.T, 1e-9)
        assertEquals(10.0, p.P, 1e-9)
    }

    @Test
    fun weightsOffIgnoreUAndE() {
        val stop = Stop(
            id = "h",
            name = "名录医院",
            address = "a",
            lat = 30.0,
            lng = 120.0,
            inOfficialList = true,
            importantUserGrade = ImportantUserGrade.SPECIAL,
            repairUrgency = RepairUrgency.URGENT,
            acceptedAtEpochMs = now - 40 * 60_000L,
        )
        val p = priorityParts(stop, now, weights, enableFaultSeverity = false, enableCustomerPriority = false)
        assertEquals(0.0, p.P, 1e-9)
    }

    @Test
    fun customerInternalNotRoutable() {
        val stop = Stop(
            id = "i", name = "内部", address = "a", lat = 1.0, lng = 1.0,
            ownershipScope = OwnershipScope.CUSTOMER_INTERNAL,
        )
        assertTrue(!isRoutable(stop))
    }

    @Test
    fun statutorySlaUnchanged() {
        assertEquals(45, StatutorySla.URBAN_MINUTES)
        assertEquals(90, StatutorySla.RURAL_MINUTES)
        assertEquals(120, StatutorySla.REMOTE_MINUTES)
    }
}
