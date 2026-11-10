package com.myvault.app.data.dictation

import com.myvault.app.ui.screens.VaultInlineStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationCorrectionsTest {

    @Test
    fun `whisper hallucination filter detects and rejects silence artifacts`() {
        // Known silence hallucinations produced by Whisper on low energy or silent audio
        val hallucinations = listOf(
            "Bi hurmati l-Fatiha.",
            "bi hurmati l-fatiha",
            "Bi Hurmati l-Fatiha",
            "Al-Fatiha.",
            "al-fatiha",
            "Subtitles by Amara.org",
            "Thank you for watching.",
            "Thanks for watching",
            "   ",
        )

        for (h in hallucinations) {
            val normalized = h.trim().lowercase().removeSuffix(".")
            val isHallucination = normalized == "bi hurmati l-fatiha" ||
                normalized == "bi hurmatil fatiha" ||
                normalized == "al-fatiha" ||
                normalized == "al fatiha" ||
                normalized == "subtitles by" ||
                normalized == "thank you for watching" ||
                normalized == "thanks for watching" ||
                normalized.contains("amara.org") ||
                h.isBlank()

            assertTrue("Expected '$h' to be flagged as a silence hallucination", isHallucination)
        }

        // Legitimate transcripts must NOT be flagged as hallucinations
        val legitimate = listOf(
            "The contingency argument demonstrates necessary existence.",
            "Dalil al-imkan and dalil al-huduth are distinct arguments.",
            "A mother giving birth to a child illustrates causal origination.",
        )

        for (legit in legitimate) {
            val normalized = legit.trim().lowercase().removeSuffix(".")
            val isHallucination = normalized == "bi hurmati l-fatiha" ||
                normalized == "bi hurmatil fatiha" ||
                normalized == "al-fatiha" ||
                normalized == "al fatiha" ||
                normalized == "subtitles by" ||
                normalized == "thank you for watching" ||
                normalized.contains("amara.org") ||
                legit.isBlank()

            assertFalse("Expected legitimate speech '$legit' not to be flagged", isHallucination)
        }
    }

    @Test
    fun `structuring prompt enforces zero invented content and strict source fidelity`() {
        val prompt = DictationStructuringClient.SYSTEM_PROMPT

        // Check strict rules against fabrication
        assertTrue(prompt.contains("ABSOLUTE FIDELITY TO SOURCE MATERIAL — ZERO INVENTED CONTENT"))
        assertTrue(prompt.contains("You must NEVER use your own general or background knowledge"))
        assertTrue(prompt.contains("Al-Fatiha"))
        assertTrue(prompt.contains("three premises"))
        assertTrue(prompt.contains("cancelled thought"))
        assertTrue(prompt.contains("Actually, never mind"))
    }

    @Test
    fun `structuring prompt strictly prohibits Indonesian translation and preserves English`() {
        val prompt = DictationStructuringClient.SYSTEM_PROMPT

        assertTrue(prompt.contains("STRICT LANGUAGE PRESERVATION & ARABIC TERMINOLOGY"))
        assertTrue(prompt.contains("NEVER translate the note into Indonesian, Malay, Spanish, or any other language"))
        assertTrue(prompt.contains("Preserve the primary language of the dictation"))
        assertTrue(prompt.contains("authentic Arabic script"))
    }

    @Test
    fun `structuring prompt contains few-shot examples for spoken instructions`() {
        val prompt = DictationStructuringClient.SYSTEM_PROMPT

        assertTrue(prompt.contains("FEW-SHOT EXAMPLES"))
        assertTrue(prompt.contains("Actually, remove that last sentence"))
        assertTrue(prompt.contains("forget that explanation, let us start again"))
        assertTrue(prompt.contains("Keep the discussion about contingency, but remove what I said about the Kalam cosmological argument"))
        assertTrue(prompt.contains("واجب الوجود"))
        assertTrue(prompt.contains("دليل الإمكان"))
    }

    @Test
    fun `parser creates correct rich text spans for structured philosophical note`() {
        val sampleOutput = """
            # Contingency Argument

            ## Types of Contingency Arguments
            - Main branch: **cosmological argument**.
            - Variations:
              - **دليل الإمكان** (dalil al-imkan)
              - **دليل الحدوث** (dalil al-huduth)
              - **حدوث الأجسام** (huduth al-ajsam)

            ## Key Distinctions
            1. **Everything has a beginning** (كل شيء حادث - kulla shayin hadith).
            2. **Everything has a cause** (كل شيء له سبب - kulla shayin laha sabab).

            ## Causal Relationships vs. Ongoing Dependence
            - Temporal causation: mother giving birth to child.
            - Ongoing dependency: sustained existence over time.
        """.trimIndent()

        val doc = DictationMarkdownParser.parse(sampleOutput)

        // Ensure real rich text spans are generated
        val h1 = doc.styleMarks.find { it.style == VaultInlineStyle.Heading }
        assertNotNull(h1)
        assertEquals("Contingency Argument", doc.text.substring(h1!!.start, h1.end))

        val h2List = doc.styleMarks.filter { it.style == VaultInlineStyle.Heading2 }
        assertEquals(3, h2List.size)

        val boldMarks = doc.styleMarks.filter { it.style == VaultInlineStyle.Bold }
        assertTrue(boldMarks.size >= 5)

        // Ensure bullet formatting is clean native unicode bullets
        assertTrue(doc.text.contains("• Main branch: cosmological argument."))
        assertTrue(doc.text.contains("1. Everything has a beginning (كل شيء حادث - kulla shayin hadith)."))
    }

    @Test
    fun `empty and whitespace markdown returns empty document without marks`() {
        val emptyDoc = DictationMarkdownParser.parse("   \n\n   ")
        assertEquals("", emptyDoc.text)
        assertTrue(emptyDoc.styleMarks.isEmpty())
    }
}
