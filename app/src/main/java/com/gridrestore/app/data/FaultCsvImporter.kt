package com.gridrestore.app.data

import com.gridrestore.app.domain.AreaType
import com.gridrestore.app.domain.HospitalLevel
import com.gridrestore.app.domain.ImportantUserGrade
import com.gridrestore.app.domain.OutageCategory
import com.gridrestore.app.domain.OwnershipScope
import com.gridrestore.app.domain.RepairUrgency
import com.gridrestore.app.domain.SafetyAccidentFlag
import com.gridrestore.app.domain.Stop
import com.opencsv.CSVReaderBuilder
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.Charset
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.util.UUID

/**
 * 支持：
 * 1) 故障表字段字典标识符表头（work_order_id, address_text, lon, lat, ...）
 * 2) 简化中文表头演示表
 */
object FaultCsvImporter {
    fun import(stream: InputStream): List<Stop> {
        val bytes = stream.readBytes()
        val text = decodeBom(bytes)
        val reader = CSVReaderBuilder(text.reader()).build()
        val rows = reader.readAll()
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().map { it.trim().removePrefix("\uFEFF") }
        val data = rows.drop(1).filter { it.any { c -> c.isNotBlank() } }
        val idx = header.mapIndexed { i, h -> h to i }.toMap()

        fun col(row: Array<String>, vararg names: String): String {
            for (n in names) {
                val i = idx[n] ?: continue
                if (i < row.size) return row[i].trim()
            }
            return ""
        }

        return data.mapNotNull { row ->
            val lon = col(row, "lon", "经度", "lng", "longitude").toDoubleOrNull()
            val lat = col(row, "lat", "纬度", "latitude").toDoubleOrNull()
            if (lon == null || lat == null) return@mapNotNull null
            val id = col(row, "work_order_id", "工单号", "id").ifBlank { UUID.randomUUID().toString() }
            val name = col(row, "nav_display_name", "故障点", "name", "地点名称").ifBlank {
                col(row, "address_text", "地址", "address").ifBlank { id }
            }
            val address = col(row, "address_text", "地址", "address").ifBlank { name }
            val inList = parseBool(col(row, "in_official_list", "是否在名录"))
            val grade = parseGrade(col(row, "important_user_grade", "重要用户等级"))
            Stop(
                id = id,
                name = name,
                address = address,
                lat = lat,
                lng = lon,
                notes = col(row, "symptom", "故障现象", "备注", "notes"),
                phone = col(row, "reporter_phone", "联系电话", "手机", "phone"),
                workOrderId = id,
                acceptedAtEpochMs = parseAccepted(col(row, "accepted_at", "受理时间"))
                    ?: parseElapsedToAccepted(col(row, "受理已过分钟", "elapsed_min")),
                ownershipScope = parseOwnership(col(row, "ownership_scope", "产权")),
                areaType = parseArea(col(row, "area_type", "区域")),
                outageCategory = parseOutage(col(row, "outage_category")),
                repairUrgency = parseUrgency(col(row, "repair_urgency", "报修紧急度")),
                safetyAccidentFlag = parseAccident(col(row, "safety_accident_flag")),
                isImportantUser = inList && grade != ImportantUserGrade.NONE,
                importantUserGrade = if (inList) grade else ImportantUserGrade.NONE,
                inOfficialList = inList,
                importantUserListId = col(row, "important_user_list_id", "名录条目ID"),
                hospitalLevel = parseHospital(col(row, "hospital_level", "医院等次")),
                serviceMinutes = col(row, "service_minutes").toIntOrNull() ?: 30,
            )
        }
    }

    private fun decodeBom(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        return String(bytes, Charset.forName("UTF-8"))
    }

    private fun parseBool(s: String): Boolean =
        s.equals("true", true) || s == "1" || s == "是" || s.equals("yes", true)

    private fun parseGrade(s: String): ImportantUserGrade = when (s.trim()) {
        "special", "特级" -> ImportantUserGrade.SPECIAL
        "class_i", "一级", "class1" -> ImportantUserGrade.CLASS_I
        "class_ii", "二级", "class2" -> ImportantUserGrade.CLASS_II
        "temporary", "临时性" -> ImportantUserGrade.TEMPORARY
        else -> ImportantUserGrade.NONE
    }

    private fun parseArea(s: String): AreaType = when (s.trim()) {
        "rural", "农村" -> AreaType.RURAL
        "remote", "边远" -> AreaType.REMOTE
        else -> AreaType.URBAN
    }

    private fun parseUrgency(s: String): RepairUrgency =
        if (s.trim() in setOf("urgent", "紧急")) RepairUrgency.URGENT else RepairUrgency.NORMAL

    private fun parseAccident(s: String): SafetyAccidentFlag = when (s.trim()) {
        "confirmed", "已确认" -> SafetyAccidentFlag.CONFIRMED
        "suspected", "疑似" -> SafetyAccidentFlag.SUSPECTED
        "na" -> SafetyAccidentFlag.NA
        else -> SafetyAccidentFlag.NO
    }

    private fun parseOwnership(s: String): OwnershipScope = when (s.trim()) {
        "customer_internal", "用户内部", "客户内部" -> OwnershipScope.CUSTOMER_INTERNAL
        "unknown" -> OwnershipScope.UNKNOWN
        else -> OwnershipScope.UTILITY
    }

    private fun parseOutage(s: String): OutageCategory = when (s.trim()) {
        "planned" -> OutageCategory.PLANNED
        "temp_outage" -> OutageCategory.TEMP_OUTAGE
        "user_illegal" -> OutageCategory.USER_ILLEGAL
        "unknown" -> OutageCategory.UNKNOWN
        else -> OutageCategory.FAULT
    }

    private fun parseHospital(s: String): HospitalLevel = when (s.trim()) {
        "tertiary", "三级", "三级医院" -> HospitalLevel.TERTIARY
        "secondary", "二级", "二级医院" -> HospitalLevel.SECONDARY
        "primary", "一级", "一级医院" -> HospitalLevel.PRIMARY
        "unknown" -> HospitalLevel.UNKNOWN
        else -> HospitalLevel.NA
    }

    private fun parseAccepted(s: String): Long? {
        if (s.isBlank()) return null
        return try {
            OffsetDateTime.parse(s).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun parseElapsedToAccepted(elapsed: String): Long? {
        val m = elapsed.toDoubleOrNull() ?: return null
        return System.currentTimeMillis() - (m * 60_000).toLong()
    }
}
