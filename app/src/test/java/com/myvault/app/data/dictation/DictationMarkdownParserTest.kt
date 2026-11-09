package com.myvault.app.data.dictation

import com.myvault.app.ui.screens.VaultInlineStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationMarkdownParserTest {

    @Test
    fun `parses headings H1 H2 H3 correctly`() {
        val markdown = """
            # Primary Cosmological Argument
            ## Contingency Branch
            ### Dalil al-Imkan
        """.trimIndent()

        val doc = DictationMarkdownParser.parse(markdown)

        assertEquals(
            "Primary Cosmological Argument\nContingency Branch\nDalil al-Imkan",
            doc.text,
        )
        assertEquals(3, doc.styleMarks.size)

        val h1 = doc.styleMarks.find { it.style == VaultInlineStyle.Heading }
        val h2 = doc.styleMarks.find { it.style == VaultInlineStyle.Heading2 }
        val h3 = doc.styleMarks.find { it.style == VaultInlineStyle.Heading3 }

        assertEquals(0, h1?.start)
        assertEquals(29, h1?.end)

        assertEquals(30, h2?.start)
        assertEquals(48, h2?.end)

        assertEquals(49, h3?.start)
        assertEquals(63, h3?.end)
    }

    @Test
    fun `parses bullet points and numbered lists`() {
        val markdown = """
            ## Key Distinctions
            - First premise: everything originated has a cause
            - Second premise: universe originated in time
            1. Numbered conclusion
        """.trimIndent()

        val doc = DictationMarkdownParser.parse(markdown)

        assertTrue(doc.text.contains("• First premise: everything originated has a cause"))
        assertTrue(doc.text.contains("• Second premise: universe originated in time"))
        assertTrue(doc.text.contains("1. Numbered conclusion"))
    }

    @Test
    fun `parses inline bold and italic formatting`() {
        val markdown = "The **wajib al-wujud** is *necessarily existent*."

        val doc = DictationMarkdownParser.parse(markdown)

        assertEquals("The wajib al-wujud is necessarily existent.", doc.text)

        val boldMark = doc.styleMarks.find { it.style == VaultInlineStyle.Bold }
        val italicMark = doc.styleMarks.find { it.style == VaultInlineStyle.Italic }

        assertEquals(4, boldMark?.start)
        assertEquals(18, boldMark?.end) // "wajib al-wujud"

        assertEquals(22, italicMark?.start)
        assertEquals(42, italicMark?.end) // "necessarily existent"
    }

    @Test
    fun `preserves Arabic script accurately`() {
        val markdown = """
            ## Theological Arguments
            - **دليل الإمكان**: The argument from contingency.
            - **كل شيء حادث**: Everything that has a beginning.
        """.trimIndent()

        val doc = DictationMarkdownParser.parse(markdown)

        assertTrue(doc.text.contains("دليل الإمكان"))
        assertTrue(doc.text.contains("كل شيء حادث"))

        val boldMarks = doc.styleMarks.filter { it.style == VaultInlineStyle.Bold }
        assertEquals(2, boldMarks.size)
    }

    @Test
    fun `handles empty and whitespace markdown`() {
        val docEmpty = DictationMarkdownParser.parse("")
        assertEquals("", docEmpty.text)
        assertTrue(docEmpty.styleMarks.isEmpty())

        val docBlank = DictationMarkdownParser.parse("   \n\n  ")
        assertEquals("", docBlank.text)
        assertTrue(docBlank.styleMarks.isEmpty())
    }
}
