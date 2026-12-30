package com.example

import com.example.domain.engine.FileIoHelper
import com.example.domain.engine.PdfToolsEngine
import com.example.domain.model.DocTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolioEnginesUnitTest {

    @Test
    fun parsePageRange_handlesSingleRangesAndDuplicates() {
        val result = PdfToolsEngine.parsePageRange("1-3, 5, 2, 7-8", maxPages = 10)
        assertEquals(listOf(0, 1, 2, 4, 6, 7), result)
    }

    @Test
    fun parsePageRange_clampsOutOfBoundsAndReversedRanges() {
        val result = PdfToolsEngine.parsePageRange("5-3, 99, 0", maxPages = 6)
        assertEquals(listOf(2, 3, 4), result)
    }

    @Test
    fun escapeXml_escapesSpecialCharactersSafely() {
        val escaped = FileIoHelper.escapeXml("""Q1 <Report> & "Notes" '2026'""")
        assertEquals("Q1 &lt;Report&gt; &amp; &quot;Notes&quot; &apos;2026&apos;", escaped)
    }

    @Test
    fun docToolCatalog_containsAllTwelveRequestedTools() {
        assertEquals(12, DocTool.entries.size)
        val ids = DocTool.entries.map { it.id }.toSet()
        assertTrue(ids.contains("scan_to_pdf"))
        assertTrue(ids.contains("image_to_pdf"))
        assertTrue(ids.contains("pdf_to_word"))
        assertTrue(ids.contains("word_to_pdf"))
        assertTrue(ids.contains("pdf_to_excel"))
        assertTrue(ids.contains("excel_to_pdf"))
        assertTrue(ids.contains("pdf_to_ppt"))
        assertTrue(ids.contains("ppt_to_pdf"))
        assertTrue(ids.contains("compress_pdf"))
        assertTrue(ids.contains("merge_pdf"))
        assertTrue(ids.contains("split_pdf"))
        assertTrue(ids.contains("sign_pdf"))
    }
}
