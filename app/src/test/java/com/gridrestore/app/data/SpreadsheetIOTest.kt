package com.gridrestore.app.data

import com.gridrestore.app.domain.StopPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class SpreadsheetIOTest {
    @Test
    fun importTemplateCsv() {
        val bytes = SpreadsheetIO.templateCsvBytes()
        val result = SpreadsheetIO.import(ByteArrayInputStream(bytes), "t.csv")
        assertEquals(2, result.stops.size)
        assertTrue(result.stops.any { it.priority == StopPriority.URGENT })
    }

    @Test
    fun importTemplateXlsxRoundTrip() {
        val bytes = SpreadsheetIO.templateXlsxBytes()
        val result = SpreadsheetIO.import(ByteArrayInputStream(bytes), "t.xlsx")
        assertEquals(2, result.stops.size)
        assertEquals("西湖印象城", result.stops[0].name)
    }

    @Test
    fun skipMissingCoords() {
        val csv = "名称,地址,经度,纬度,备注,优先级\n坏行,某地,,,备注,普通优先级\n"
        val result = SpreadsheetIO.import(ByteArrayInputStream(csv.toByteArray()), "a.csv")
        assertEquals(0, result.stops.size)
        assertEquals(1, result.skipped)
    }
}
