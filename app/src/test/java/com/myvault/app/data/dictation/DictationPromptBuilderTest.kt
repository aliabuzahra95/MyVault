package com.myvault.app.data.dictation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationPromptBuilderTest {

    @Test
    fun defaultGlossaryContainsAllRequiredIslamicTheologicalTerms() {
        val prompt = DictationPromptBuilder.DEFAULT_ISLAMIC_GLOSSARY

        val requiredTerms = listOf(
            "Ibn Taymiyyah",
            "kalam",
            "aqidah",
            "tawhid",
            "wajib al-wujud",
            "dalil al-imkan",
            "jawhar",
            "arad",
            "huduth",
            "sifat",
            "contingency",
            "necessary existence",
            "cosmological argument",
            "hadith",
            "sunnah",
            "usul al-fiqh",
        )

        for (term in requiredTerms) {
            assertTrue("Expected prompt to contain '$term'", prompt.contains(term, ignoreCase = true))
        }
    }

    @Test
    fun buildPromptAppendsCustomTermsCorrectly() {
        val basePrompt = DictationPromptBuilder.buildPrompt(null)
        assertTrue(basePrompt.contains("Ibn Taymiyyah"))

        val withCustom = DictationPromptBuilder.buildPrompt("Abu al-Hasan al-Ash'ari, Maturidi")
        assertTrue(withCustom.contains("Ibn Taymiyyah"))
        assertTrue(withCustom.contains("Abu al-Hasan al-Ash'ari"))
        assertTrue(withCustom.contains("Maturidi"))
    }

    @Test
    fun buildPromptIgnoresBlankCustomTerms() {
        val basePrompt = DictationPromptBuilder.buildPrompt(null)
        val blankPrompt = DictationPromptBuilder.buildPrompt("   ")
        assertFalse(blankPrompt.endsWith(","))
        assertFalse(blankPrompt.endsWith(" "))
        assertTrue(basePrompt == blankPrompt)
    }
}
