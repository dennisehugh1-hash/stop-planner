package com.gridrestore.app.nav

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.gridrestore.app.domain.DefaultNavApp
import com.gridrestore.app.domain.LatLng
import com.gridrestore.app.domain.Stop
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * 逐站交棒到官方导航 App。不实现应用内 turn-by-turn。
 * URI 依据各厂商公开文档；坐标按 GCJ-02 约定。
 */
object NavHandoff {
    private fun enc(s: String): String =
        URLEncoder.encode(s, StandardCharsets.UTF_8.name())

    fun amapUri(from: LatLng, fromName: String, stop: Stop): Uri {
        // androidamap 优先；失败时可用 https://uri.amap.com
        val data =
            "androidamap://route?sourceApplication=GridRestore" +
                "&slat=${from.lat}&slon=${from.lng}&sname=${enc(fromName)}" +
                "&dlat=${stop.lat}&dlon=${stop.lng}&dname=${enc(stop.name)}" +
                "&dev=0&t=0"
        return Uri.parse(data)
    }

    fun amapHttpUri(from: LatLng, fromName: String, stop: Stop): Uri {
        val fromPart = "${from.lng},${from.lat},${enc(fromName)}"
        val toPart = "${stop.lng},${stop.lat},${enc(stop.name)}"
        return Uri.parse(
            "https://uri.amap.com/navigation?from=$fromPart&to=$toPart&mode=car&policy=0&src=GridRestore&coordinate=gaode&callnative=1"
        )
    }

    fun baiduUri(from: LatLng, fromName: String, stop: Stop): Uri {
        val data =
            "baidumap://map/direction?origin=name:${enc(fromName)}|latlng:${from.lat},${from.lng}" +
                "&destination=name:${enc(stop.name)}|latlng:${stop.lat},${stop.lng}" +
                "&mode=driving&coord_type=gcj02&src=GridRestore"
        return Uri.parse(data)
    }

    fun tencentUri(from: LatLng, fromName: String, stop: Stop): Uri {
        val data =
            "qqmap://map/routeplan?type=drive" +
                "&from=${enc(fromName)}&fromcoord=${from.lat},${from.lng}" +
                "&to=${enc(stop.name)}&tocoord=${stop.lat},${stop.lng}" +
                "&referer=GridRestore"
        return Uri.parse(data)
    }

    fun systemGeoUri(stop: Stop): Uri =
        Uri.parse("geo:${stop.lat},${stop.lng}?q=${stop.lat},${stop.lng}(${enc(stop.name)})")

    fun launch(context: Context, preferred: DefaultNavApp, from: LatLng, fromName: String, stop: Stop): Boolean {
        val attempts: List<Uri> = when (preferred) {
            DefaultNavApp.AMAP -> listOf(amapUri(from, fromName, stop), amapHttpUri(from, fromName, stop), baiduUri(from, fromName, stop), tencentUri(from, fromName, stop), systemGeoUri(stop))
            DefaultNavApp.BAIDU -> listOf(baiduUri(from, fromName, stop), amapUri(from, fromName, stop), tencentUri(from, fromName, stop), systemGeoUri(stop))
            DefaultNavApp.TENCENT -> listOf(tencentUri(from, fromName, stop), amapUri(from, fromName, stop), baiduUri(from, fromName, stop), systemGeoUri(stop))
            DefaultNavApp.SYSTEM -> listOf(systemGeoUri(stop), amapHttpUri(from, fromName, stop))
        }
        for (uri in attempts) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                // try next
            } catch (_: Exception) {
                // try next
            }
        }
        return false
    }
}
