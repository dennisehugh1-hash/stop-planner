package com.gridrestore.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OptimizerTest {
    @Test
    fun allNormalUsesDistanceObjective() {
        val now = System.currentTimeMillis()
        val stops = listOf(
            Stop("a", "A", "addr", 30.28, 120.12, priority = StopPriority.NORMAL),
            Stop("b", "B", "addr", 30.29, 120.13, priority = StopPriority.NORMAL),
            Stop("c", "C", "addr", 30.30, 120.14, priority = StopPriority.NORMAL),
        )
        val plan = RouteOptimizer().optimize(
            origin = LatLng(30.27, 120.15),
            stops = stops,
            settings = AppSettings(),
            nowEpochMs = now,
        )
        assertEquals(OptimizeObjective.DISTANCE, plan.objective)
        assertEquals(3, plan.legs.size)
    }

    @Test
    fun elevatedPriorityUsesUserPriorityObjective() {
        val now = System.currentTimeMillis()
        val stops = listOf(
            Stop("a", "A", "addr", 30.28, 120.12, priority = StopPriority.NORMAL),
            Stop("b", "B", "addr", 30.29, 120.13, priority = StopPriority.HIGHEST),
            Stop("c", "C", "addr", 30.30, 120.14, priority = StopPriority.URGENT),
        )
        val plan = RouteOptimizer().optimize(
            origin = LatLng(30.27, 120.15),
            stops = stops,
            settings = AppSettings(),
            nowEpochMs = now,
        )
        assertEquals(OptimizeObjective.USER_PRIORITY, plan.objective)
        assertTrue(plan.legs.isNotEmpty())
        // Highest should tend to appear early
        val firstIds = plan.legs.take(2).map { it.stop.id }
        assertTrue("b" in firstIds || plan.legs.first().stop.priority == StopPriority.HIGHEST)
    }
}
