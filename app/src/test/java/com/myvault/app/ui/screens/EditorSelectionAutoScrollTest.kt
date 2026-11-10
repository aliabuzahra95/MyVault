package com.myvault.app.ui.screens

import androidx.compose.ui.text.TextRange
import org.junit.Assert.*
import org.junit.Test

class EditorSelectionAutoScrollTest {

    @Test
    fun testEditorSelectionVelocityEdgeBandsAndMiddle() {
        val top = 100f
        val bottom = 900f
        val band = 60f
        val maxSpeed = 750f

        // Middle area: exactly 0
        assertEquals(0f, editorSelectionVelocity(500f, top, bottom, band, maxSpeed), 0.001f)
        assertEquals(0f, editorSelectionVelocity(200f, top, bottom, band, maxSpeed), 0.001f)
        assertEquals(0f, editorSelectionVelocity(800f, top, bottom, band, maxSpeed), 0.001f)

        // Top edge: exactly at threshold is 0
        assertEquals(0f, editorSelectionVelocity(160f, top, bottom, band, maxSpeed), 0.001f)
        // Halfway inside top band: -375f
        assertEquals(-375f, editorSelectionVelocity(130f, top, bottom, band, maxSpeed), 0.001f)
        // At or beyond top edge: clamped to -maxSpeed
        assertEquals(-750f, editorSelectionVelocity(100f, top, bottom, band, maxSpeed), 0.001f)
        assertEquals(-750f, editorSelectionVelocity(50f, top, bottom, band, maxSpeed), 0.001f)

        // Bottom edge: exactly at threshold is 0
        assertEquals(0f, editorSelectionVelocity(840f, top, bottom, band, maxSpeed), 0.001f)
        // Halfway inside bottom band: +375f
        assertEquals(375f, editorSelectionVelocity(870f, top, bottom, band, maxSpeed), 0.001f)
        // At or beyond bottom edge: clamped to +maxSpeed
        assertEquals(750f, editorSelectionVelocity(900f, top, bottom, band, maxSpeed), 0.001f)
        assertEquals(750f, editorSelectionVelocity(950f, top, bottom, band, maxSpeed), 0.001f)

        // Degenerate viewports
        assertEquals(0f, editorSelectionVelocity(100f, 500f, 500f, band, maxSpeed), 0.001f)
        assertEquals(0f, editorSelectionVelocity(100f, 500f, 400f, band, maxSpeed), 0.001f)
        assertEquals(0f, editorSelectionVelocity(100f, top, bottom, 0f, maxSpeed), 0.001f)
    }

    @Test
    fun testEditorExtendSelectionWithAnchorPreservesNonCollapsedRanges() {
        val fallback = TextRange(50, 100)

        // Dragging end handle forward
        assertEquals(TextRange(50, 250), editorExtendSelectionWithAnchor(50, 250, fallback))

        // Dragging end handle backward past anchor (reversing direction)
        assertEquals(TextRange(10, 50), editorExtendSelectionWithAnchor(50, 10, fallback))

        // Dragging start handle backward (expanding upward)
        assertEquals(TextRange(5, 100), editorExtendSelectionWithAnchor(100, 5, fallback))

        // Dragging start handle forward past anchor (reversing direction)
        assertEquals(TextRange(100, 300), editorExtendSelectionWithAnchor(100, 300, fallback))

        // When offset hits exactly the fixed anchor, do not collapse: return fallback
        assertEquals(fallback, editorExtendSelectionWithAnchor(50, 50, fallback))
        assertEquals(fallback, editorExtendSelectionWithAnchor(100, 100, fallback))
    }

    @Test
    fun testContinuousAutoScrollExtendsSelectionAcrossFrames() {
        val fixedAnchor = 100
        var currentSelection = TextRange(100, 150)
        var simulatedDocumentOffset = 150

        // Simulate 10 frames of downward edge scrolling where finger is stationary near bottom
        val dt = 0.016f // 60 FPS frame time
        val velocity = 750f
        var accumulatedScroll = 0f

        for (frame in 1..10) {
            val delta = velocity * dt
            accumulatedScroll += delta
            // Assume 1 character per ~20px
            simulatedDocumentOffset = 150 + (accumulatedScroll / 20f).toInt()
            currentSelection = editorExtendSelectionWithAnchor(fixedAnchor, simulatedDocumentOffset, currentSelection)
            assertFalse("Selection must never collapse during auto-scroll", currentSelection.collapsed)
            assertEquals("Start anchor must stay fixed", fixedAnchor, currentSelection.start)
            assertTrue("End must expand continuously", currentSelection.end >= 150)
        }

        assertTrue("After 10 frames of scrolling, selection must be significantly expanded", currentSelection.end > 150)
    }

    @Test
    fun testReversingDirectionSmoothlyInvertsWithoutCollapsing() {
        val initialStart = 100
        val fixedAnchor = initialStart
        var currentSelection = TextRange(100, 200)

        // Drag end handle backward until crossing anchor
        val dragOffsets = listOf(180, 140, 120, 101, 100, 95, 60, 20, 0)
        for (offset in dragOffsets) {
            val updated = editorExtendSelectionWithAnchor(fixedAnchor, offset, currentSelection)
            assertFalse("Selection must never collapse when crossing anchor at offset=$offset", updated.collapsed)
            assertTrue("Selection start must always be <= end", updated.start <= updated.end)
            currentSelection = updated
        }

        assertEquals("Selection must span from 0 to fixed anchor 100 after reverse dragging", TextRange(0, 100), currentSelection)
    }
}
