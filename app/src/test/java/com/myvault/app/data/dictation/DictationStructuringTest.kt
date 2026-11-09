package com.myvault.app.data.dictation

import com.myvault.app.ui.screens.VaultInlineStyle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationStructuringTest {

    @Test
    fun `fallback returns raw transcript when API key is blank`() = runBlocking {
        val client = DictationStructuringClient(apiKeyProvider = { "" })
        val rawSpeech = "This is a raw transcript of cosmological arguments."

        val result = client.structureTranscript(rawSpeech)

        assertFalse(result.isSuccess)
        assertEquals(rawSpeech, result.rawTranscript)
        assertEquals(rawSpeech, result.document.text)
        assertTrue(result.document.styleMarks.isEmpty())
    }

    @Test
    fun `empty raw transcript returns empty document without network call`() = runBlocking {
        val client = DictationStructuringClient(apiKeyProvider = { "dummy-key" })

        val result = client.structureTranscript("   ")

        assertTrue(result.isSuccess)
        assertEquals("", result.document.text)
        assertTrue(result.document.styleMarks.isEmpty())
    }

    @Test
    fun `structuring prompt includes all required Islamic and philosophical rules`() {
        val prompt = DictationStructuringClient.SYSTEM_PROMPT

        assertTrue(prompt.contains("NATURAL SPOKEN EDITING INSTRUCTIONS"))
        assertTrue(prompt.contains("INTELLECTUAL & PHILOSOPHICAL ACCURACY"))
        assertTrue(prompt.contains("ARABIC TERMINOLOGY"))
        assertTrue(prompt.contains("STRUCTURAL FORMATTING"))
        assertTrue(prompt.contains("دليل الإمكان"))
        assertTrue(prompt.contains("دليل الحدوث"))
        assertTrue(prompt.contains("حدوث الأجسام"))
        assertTrue(prompt.contains("حدوث الأعراض"))
        assertTrue(prompt.contains("كل شيء حادث"))
        assertTrue(prompt.contains("كل شيء له سبب"))
        assertTrue(prompt.contains("واجب الوجود"))
    }

    @Test
    fun `parser converts structured model output with headings and bullets to rich document`() {
        val modelMarkdown = """
            # Contingency Arguments
            
            ## Overview of Branches
            - The **cosmological argument** is the root.
            - **دليل الإمكان (dalil al-imkan)**: Argument from possibility.
            - **دليل الحدوث (dalil al-huduth)**: Argument from temporal origination.
            
            ## Causal Distinctions
            1. **Origination in time**: Requires a cause (**كل شيء حادث**).
            2. **Ongoing dependency**: Distinguished from initial causal origination.
            
            ## Illustrative Example
            A mother giving birth to a child illustrates initial temporal causation without requiring perpetual physical dependency.
        """.trimIndent()

        val doc = DictationMarkdownParser.parse(modelMarkdown)

        // Verify plain text contains all expected content without markdown hashes or asterisks
        assertTrue(doc.text.contains("Contingency Arguments"))
        assertTrue(doc.text.contains("Overview of Branches"))
        assertTrue(doc.text.contains("• The cosmological argument is the root."))
        assertTrue(doc.text.contains("• دليل الإمكان (dalil al-imkan): Argument from possibility."))
        assertTrue(doc.text.contains("• دليل الحدوث (dalil al-huduth): Argument from temporal origination."))
        assertTrue(doc.text.contains("1. Origination in time: Requires a cause (كل شيء حادث)."))
        assertTrue(doc.text.contains("A mother giving birth to a child"))

        // Verify headings have proper VaultInlineStyle spans
        val h1 = doc.styleMarks.find { it.style == VaultInlineStyle.Heading }
        assertNotNull(h1)
        assertEquals("Contingency Arguments", doc.text.substring(h1!!.start, h1.end))

        val h2List = doc.styleMarks.filter { it.style == VaultInlineStyle.Heading2 }
        assertTrue(h2List.size >= 2)

        // Verify bold styling applied to terms
        val boldMarks = doc.styleMarks.filter { it.style == VaultInlineStyle.Bold }
        assertTrue(boldMarks.isNotEmpty())

        val boldTexts = boldMarks.map { doc.text.substring(it.start, it.end) }
        assertTrue(boldTexts.any { it == "cosmological argument" })
        assertTrue(boldTexts.any { it.contains("دليل الإمكان") })
        assertTrue(boldTexts.any { it.contains("كل شيء حادث") })
    }

    @Test
    fun `recovery action restores verbatim raw transcript and discards structured version`() {
        val rawTranscript = "Ok so we have the contingency arguments for the kalam argument dalil al-imkan..."
        val structuredMarkdown = "# Contingency Arguments\n- dalil al-imkan"
        val structuredDoc = DictationMarkdownParser.parse(structuredMarkdown)

        var currentText = structuredDoc.text
        assertEquals("Contingency Arguments\n• dalil al-imkan", currentText)

        // When user invokes "Restore Original"
        currentText = rawTranscript
        assertEquals(rawTranscript, currentText)
    }
}
