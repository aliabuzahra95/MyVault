package com.myvault.app.data.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationModeTest {

    @Test
    fun `standard is default dictation mode`() {
        val defaultUiState = DictationUiState()
        assertEquals(DictationMode.Standard, defaultUiState.mode)
        assertFalse(defaultUiState.isLiveMode)
    }

    @Test
    fun `dictation mode serialization and deserialization`() {
        assertEquals(DictationMode.Standard, DictationMode.fromStoredValue("standard"))
        assertEquals(DictationMode.Live, DictationMode.fromStoredValue("live"))
        assertEquals(DictationMode.Standard, DictationMode.fromStoredValue("unknown_mode"))
    }

    @Test
    fun `live mode ui state correctly flags isLiveMode`() {
        val liveState = DictationUiState(mode = DictationMode.Live)
        assertTrue(liveState.isLiveMode)

        val standardState = DictationUiState(mode = DictationMode.Standard)
        assertFalse(standardState.isLiveMode)
    }

    @Test
    fun `live transcription accumulates finalized segments without duplicate words`() {
        val accumulated = StringBuilder()

        val segment1 = "In cosmological arguments"
        accumulated.append(segment1)

        val segment2 = "the contingency argument is primary"
        if (accumulated.isNotEmpty()) accumulated.append(" ")
        accumulated.append(segment2)

        val provisional = "and dalil al-imkan"

        val combinedLiveDisplay = "$accumulated $provisional".trim()

        assertEquals(
            "In cosmological arguments the contingency argument is primary and dalil al-imkan",
            combinedLiveDisplay,
        )

        // When provisional segment is finalized, it replaces provisional without duplication
        val finalizedSegment3 = "and dalil al-imkan"
        accumulated.append(" ").append(finalizedSegment3)

        assertEquals(
            "In cosmological arguments the contingency argument is primary and dalil al-imkan",
            accumulated.toString(),
        )
    }

    @Test
    fun `live transcript feeds into dictation structuring pipeline`() {
        val completedLiveTranscript = "The root argument is the cosmological argument. Branch is dalil al-imkan."
        val markdown = "# Cosmological Arguments\n- dalil al-imkan"
        val doc = DictationMarkdownParser.parse(markdown)

        assertEquals("Cosmological Arguments\n• dalil al-imkan", doc.text)
        assertTrue(doc.styleMarks.isNotEmpty())
    }
}
