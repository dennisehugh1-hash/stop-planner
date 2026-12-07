package com.gridrestore.app.data

import com.gridrestore.app.domain.LatLng
import com.gridrestore.app.domain.Stop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 可选：高德驾车距离测量/路径规划批量能力（需用户自备 Web 服务 Key）。
 * 失败时返回 null，由优化器回退近似距离。
 * 文档：https://lbs.amap.com/
 */
object AmapMatrixClient {
    suspend fun drivingDurationMatrixMin(
        key: String,
        origin: LatLng,
        stops: List<Stop>,
        avoidCongestion: Boolean,
    ): Array<DoubleArray>? = withContext(Dispatchers.IO) {
        if (key.isBlank() || stops.isEmpty()) return@withContext null
        // 简化：用两两 polyline 距离测量接口不开放时，改为逐对 driving 路径（点数少时可用）。
        // 正式生产应换批量算路；此处对 N<=12 做逐对请求，超时/失败则整体放弃。
        if (stops.size > 12) return@withContext null
        val points = listOf(origin) + stops.map { LatLng(it.lat, it.lng) }
        val n = points.size
        val matrix = Array(n) { DoubleArray(n) { 0.0 } }
        try {
            for (i in 0 until n) for (j in 0 until n) {
                if (i == j) continue
                val sec = fetchDurationSec(key, points[i], points[j], avoidCongestion) ?: return@withContext null
                matrix[i][j] = sec / 60.0
            }
            matrix
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchDurationSec(key: String, from: LatLng, to: LatLng, avoid: Boolean): Int? {
        val strategy = if (avoid) 10 else 0 // 高德策略码以开放平台文档为准；无 Key 时本路径不会调用
        val url = URL(
            "https://restapi.amap.com/v3/direction/driving?" +
                "origin=${from.lng},${from.lat}&destination=${to.lng},${to.lat}" +
                "&extensions=base&strategy=$strategy&key=${URLEncoder.encode(key, "UTF-8")}"
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            requestMethod = "GET"
        }
        conn.inputStream.bufferedReader().use { reader ->
            val body = reader.readText()
            val json = JSONObject(body)
            if (json.optString("status") != "1") return null
            val route = json.getJSONObject("route")
            val paths = route.getJSONArray("paths")
            if (paths.length() == 0) return null
            return paths.getJSONObject(0).getString("duration").toIntOrNull()
        }
    }
}
