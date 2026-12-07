package com.gridrestore.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OptimizerTest {
    @Test
    fun excludesCustomerInternal() {
        val now = System.currentTimeMillis()
        val stops = listOf(
            Stop("a", "A", "addr", 30.28, 120.12, acceptedAtEpochMs = now),
            Stop("b", "B", "addr", 30.29, 120.13, acceptedAtEpochMs = now),
            Stop("c", "C", "addr", 30.30, 120.14, acceptedAtEpochMs = now, ownershipScope = OwnershipScope.CUSTOMER_INTERNAL),
        )
        val plan = RouteOptimizer().optimize(
            origin = LatLng(30.27, 120.15),
            stops = stops,
            settings = AppSettings(),
            nowEpochMs = now,
        )
        assertEquals(2, plan.legs.size)
        assertTrue(plan.legs.none { it.stop.id == "c" })
        assertTrue(!plan.usedLiveMatrix)
    }
}
