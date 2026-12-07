package com.gridrestore.app.domain

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val EARTH_KM = 6371.0

fun haversineKm(a: LatLng, b: LatLng): Double {
    fun r(deg: Double) = deg * Math.PI / 180.0
    val dLat = r(b.lat - a.lat)
    val dLng = r(b.lng - a.lng)
    val lat1 = r(a.lat)
    val lat2 = r(b.lat)
    val h = sin(dLat / 2).let { it * it } +
        cos(lat1) * cos(lat2) * sin(dLng / 2).let { it * it }
    return 2 * EARTH_KM * asin(min(1.0, sqrt(h)))
}

fun roadKm(a: LatLng, b: LatLng, roadFactor: Double): Double = haversineKm(a, b) * roadFactor

fun travelMinApprox(a: LatLng, b: LatLng, area: AreaType, weights: EngineeringWeights): Double {
    val km = roadKm(a, b, weights.roadFactor)
    val speed = when (area) {
        AreaType.URBAN -> weights.urbanSpeedKmh
        AreaType.RURAL -> weights.ruralSpeedKmh
        AreaType.REMOTE -> weights.remoteSpeedKmh
    }
    return (km / speed) * 60.0
}
