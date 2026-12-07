package com.gridrestore.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PriorityTest {
    @Test
    fun parseLabels() {
        assertEquals(StopPriority.HIGHEST, StopPriority.fromLabelOrDefault("最高优先级"))
        assertEquals(StopPriority.URGENT, StopPriority.fromLabelOrDefault("紧急情况"))
        assertEquals(StopPriority.NORMAL, StopPriority.fromLabelOrDefault("普通优先级"))
        assertEquals(StopPriority.HIGHEST, StopPriority.fromLabelOrDefault("最高"))
        assertEquals(StopPriority.URGENT, StopPriority.fromLabelOrDefault("紧急"))
        assertEquals(StopPriority.NORMAL, StopPriority.fromLabelOrDefault(null))
        assertEquals(StopPriority.NORMAL, StopPriority.fromLabelOrDefault(""))
    }

    @Test
    fun userPriorityScoresAreEngineeringParams() {
        val w = EngineeringWeights()
        assertEquals(100.0, w.userPriorityScore(StopPriority.HIGHEST), 1e-9)
        assertEquals(55.0, w.userPriorityScore(StopPriority.URGENT), 1e-9)
        assertEquals(0.0, w.userPriorityScore(StopPriority.NORMAL), 1e-9)
        assertTrue(w.note.contains("工程参数"))
    }

    @Test
    fun hospitalNotOnListStillZeroWhenGridCustomerWeightOn() {
        val now = 1_000_000_000_000L
        val stop = Stop(
            id = "x", name = "医院", address = "a", lat = 30.0, lng = 120.0,
            inOfficialList = false,
            importantUserGrade = ImportantUserGrade.CLASS_I,
            hospitalLevel = HospitalLevel.TERTIARY,
            acceptedAtEpochMs = now - 10 * 60_000L,
        )
        val p = priorityParts(stop, now, EngineeringWeights(), true, true)
        assertEquals(0.0, p.U, 1e-9)
    }

    @Test
    fun statutorySlaUnchanged() {
        assertEquals(45, StatutorySla.URBAN_MINUTES)
        assertEquals(90, StatutorySla.RURAL_MINUTES)
        assertEquals(120, StatutorySla.REMOTE_MINUTES)
    }
}
