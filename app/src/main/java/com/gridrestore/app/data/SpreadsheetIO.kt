package com.gridrestore.app.data

import com.gridrestore.app.domain.Stop
import com.gridrestore.app.domain.StopPriority
import com.opencsv.CSVReaderBuilder
import com.opencsv.CSVWriter
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.Charset
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ImportResult(
    val stops: List<Stop>,
    val skipped: Int,
    val messages: List<String>,
)

object SpreadsheetIO {
    val HEADERS = listOf("名称", "地址", "经度", "纬度", "备注", "优先级")

    /** 标准模板：表头 + 两行示例。优先级只能是三档原文。 */
    fun templateCsvBytes(): ByteArray {
        val rows = listOf(
            HEADERS.toTypedArray(),
            arrayOf("西湖印象城", "杭州市西湖区古墩路588号", "120.1001", "30.2901", "示例可删", "普通优先级"),
            arrayOf("城西银泰", "杭州市西湖区丰潭路380号", "120.1102", "30.2852", "", "紧急情况"),
        )
        val bos = ByteArrayOutputStream()
        // UTF-8 BOM for Excel
        bos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        CSVWriter(OutputStreamWriter(bos, Charsets.UTF_8)).use { w ->
            rows.forEach { w.writeNext(it) }
        }
        return bos.toByteArray()
    }

    fun templateXlsxBytes(): ByteArray = MinimalXlsx.writeSheet("停靠点", listOf(
        HEADERS,
        listOf("西湖印象城", "杭州市西湖区古墩路588号", "120.1001", "30.2901", "示例可删", "普通优先级"),
        listOf("城西银泰", "杭州市西湖区丰潭路380号", "120.1102", "30.2852", "", "紧急情况"),
    ))

    fun import(stream: InputStream, fileNameHint: String? = null): ImportResult {
        val bytes = stream.readBytes()
        val name = fileNameHint?.lowercase().orEmpty()
        val table = when {
            name.endsWith(".xlsx") || looksLikeZip(bytes) -> MinimalXlsx.readFirstSheet(bytes)
            else -> readCsv(bytes)
        }
        if (table.isEmpty()) return ImportResult(emptyList(), 0, listOf("文件为空"))
        val header = table.first().map { it.trim().removePrefix("\uFEFF") }
        val idx = headerMap(header)
        if (idx["地址"] == null && idx["名称"] == null) {
            return ImportResult(emptyList(), table.size - 1, listOf("缺少必要列：需要「名称」或「地址」"))
        }
        val stops = mutableListOf<Stop>()
        val messages = mutableListOf<String>()
        var skipped = 0
        table.drop(1).forEachIndexed { rowIndex, row ->
            val lineNo = rowIndex + 2
            fun cell(key: String): String {
                val i = idx[key] ?: return ""
                return row.getOrNull(i)?.trim().orEmpty()
            }
            val nameCell = cell("名称").ifBlank { cell("地点名称") }
            val address = cell("地址").ifBlank { cell("地点地址") }
            if (nameCell.isBlank() && address.isBlank()) {
                skipped++; return@forEachIndexed
            }
            val lng = cell("经度").ifBlank { cell("lon") }.ifBlank { cell("lng") }.toDoubleOrNull()
            val lat = cell("纬度").ifBlank { cell("lat") }.toDoubleOrNull()
            if (lng == null || lat == null) {
                skipped++
                messages += "第${lineNo}行缺少有效经纬度，已跳过"
                return@forEachIndexed
            }
            if (lng !in -180.0..180.0 || lat !in -90.0..90.0) {
                skipped++
                messages += "第${lineNo}行经纬度超出范围，已跳过"
                return@forEachIndexed
            }
            val rawPriority = cell("优先级").ifBlank { cell("优先级级别") }.ifBlank { cell("priority") }
            val priority = StopPriority.fromLabelOrDefault(rawPriority.ifBlank { null })
            if (rawPriority.isNotBlank() && priority.label != rawPriority.trim() &&
                StopPriority.entries.none { it.label == rawPriority.trim() }
            ) {
                // alias mapped or unknown→NORMAL already; note if unknown-looking
                if (StopPriority.fromLabelOrDefault(rawPriority) == StopPriority.NORMAL &&
                    rawPriority.trim() !in setOf("普通优先级", "普通", "正常", "normal", "一般", "P2", "3", "低")
                ) {
                    messages += "第${lineNo}行优先级「$rawPriority」无法识别，已设为普通优先级"
                }
            }
            stops += Stop(
                id = UUID.randomUUID().toString(),
                name = nameCell.ifBlank { address },
                address = address.ifBlank { nameCell },
                lat = lat,
                lng = lng,
                notes = cell("备注"),
                priority = priority,
            )
        }
        return ImportResult(stops, skipped, messages)
    }

    private fun headerMap(header: List<String>): Map<String, Int> {
        val aliases = mapOf(
            "名称" to listOf("名称", "地点名称", "name", "停靠点", "故障点"),
            "地址" to listOf("地址", "地点地址", "address"),
            "经度" to listOf("经度", "lon", "lng", "longitude"),
            "纬度" to listOf("纬度", "lat", "latitude"),
            "备注" to listOf("备注", "notes", "说明"),
            "优先级" to listOf("优先级", "优先级级别", "priority"),
        )
        val map = mutableMapOf<String, Int>()
        header.forEachIndexed { i, h ->
            val key = h.trim()
            for ((canon, alist) in aliases) {
                if (alist.any { it.equals(key, true) }) map.putIfAbsent(canon, i)
            }
        }
        return map
    }

    private fun readCsv(bytes: ByteArray): List<List<String>> {
        val text = decodeBom(bytes)
        return CSVReaderBuilder(InputStreamReader(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))).build()
            .readAll()
            .map { it.toList() }
    }

    private fun decodeBom(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        return String(bytes, Charset.forName("UTF-8"))
    }

    private fun looksLikeZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
}

/** 极简 xlsx 读写（仅字符串表 + 首表），避免引入 Apache POI。 */
object MinimalXlsx {
    fun writeSheet(sheetName: String, rows: List<List<String>>): ByteArray {
        val shared = linkedMapOf<String, Int>()
        fun sid(s: String): Int = shared.getOrPut(s) { shared.size }
        rows.forEach { r -> r.forEach { sid(it) } }
        val sst = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${rows.sumOf { it.size }}" uniqueCount="${shared.size}">""")
            shared.keys.forEach { s ->
                append("<si><t>").append(xmlEscape(s)).append("</t></si>")
            }
            append("</sst>")
        }
        val sheet = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            rows.forEachIndexed { rIdx, row ->
                append("""<row r="${rIdx + 1}">""")
                row.forEachIndexed { cIdx, value ->
                    val ref = cellRef(cIdx, rIdx + 1)
                    val i = shared[value]!!
                    append("""<c r="$ref" t="s"><v>$i</v></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }
        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
<sheets><sheet name="${xmlEscape(sheetName)}" sheetId="1" r:id="rId1"/></sheets></workbook>"""
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
        val wbRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
</Relationships>"""
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
<Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
</Types>"""

        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            fun put(path: String, data: String) {
                val bytes = data.toByteArray(Charsets.UTF_8)
                val e = ZipEntry(path)
                e.method = ZipEntry.STORED
                e.size = bytes.size.toLong()
                e.compressedSize = bytes.size.toLong()
                val crc = CRC32(); crc.update(bytes); e.crc = crc.value
                z.putNextEntry(e); z.write(bytes); z.closeEntry()
            }
            put("[Content_Types].xml", contentTypes)
            put("_rels/.rels", rels)
            put("xl/workbook.xml", workbook)
            put("xl/_rels/workbook.xml.rels", wbRels)
            put("xl/worksheets/sheet1.xml", sheet)
            put("xl/sharedStrings.xml", sst)
        }
        return bos.toByteArray()
    }

    fun readFirstSheet(bytes: ByteArray): List<List<String>> {
        val files = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                files[e.name] = z.readBytes()
                e = z.nextEntry
            }
        }
        val sstXml = files["xl/sharedStrings.xml"]?.toString(Charsets.UTF_8).orEmpty()
        val shared = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
            .findAll(sstXml)
            .map { xmlUnescape(it.groupValues[1]) }
            .toList()
        val sheetXml = files.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") }?.value
            ?.toString(Charsets.UTF_8).orEmpty()
        if (sheetXml.isEmpty()) return emptyList()
        val rows = mutableListOf<List<String>>()
        val rowRe = Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
        val cellRe = Regex("""<c([^>]*)>(?:.*?<v>(.*?)</v>)?""", RegexOption.DOT_MATCHES_ALL)
        for (rowMatch in rowRe.findAll(sheetXml)) {
            val cells = mutableMapOf<Int, String>()
            var maxCol = -1
            for (c in cellRe.findAll(rowMatch.groupValues[1])) {
                val attrs = c.groupValues[1]
                val ref = Regex("""r="([A-Z]+)(\d+)"""").find(attrs)?.groupValues?.get(1) ?: continue
                val col = colIndex(ref)
                maxCol = maxOf(maxCol, col)
                val t = if (attrs.contains("t=\"s\"")) "s" else ""
                val v = c.groupValues.getOrNull(2).orEmpty()
                cells[col] = if (t == "s") shared.getOrNull(v.toIntOrNull() ?: -1).orEmpty() else v
            }
            if (maxCol < 0) continue
            rows += (0..maxCol).map { cells[it].orEmpty() }
        }
        return rows
    }

    private fun cellRef(col: Int, row: Int): String {
        var c = col
        val sb = StringBuilder()
        while (c >= 0) {
            sb.insert(0, ('A' + c % 26))
            c = c / 26 - 1
        }
        return "$sb$row"
    }

    private fun colIndex(ref: String): Int {
        var n = 0
        for (ch in ref) n = n * 26 + (ch - 'A' + 1)
        return n - 1
    }

    private fun xmlEscape(s: String) = s
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun xmlUnescape(s: String) = s
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")
}
