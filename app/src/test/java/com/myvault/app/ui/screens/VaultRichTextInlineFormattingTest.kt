package com.myvault.app.ui.screens

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultRichTextInlineFormattingTest {

    @Test
    fun test1_boldOffAfterSpace() {
        // 1. Enable Bold
        var value = TextFieldValue("", selection = TextRange(0))
        var marks = emptyList<VaultStyleMark>()
        var pendingStyles: Set<VaultInlineStyle>? = null

        val boldOn = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Bold)
        pendingStyles = boldOn.pendingStyles
        assertEquals(setOf(VaultInlineStyle.Bold), pendingStyles)
        assertTrue(boldOn.marks.isEmpty())

        // 2. Type "Alpha"
        val alphaValue = TextFieldValue("Alpha", selection = TextRange(5))
        marks = handleVaultRichTextChange(value, alphaValue, marks, pendingStyles)
        value = alphaValue
        pendingStyles = null
        assertEquals(1, marks.size)
        assertEquals(VaultStyleMark(0, 5, VaultInlineStyle.Bold), marks[0])

        // 3. Press Space
        val spaceValue = TextFieldValue("Alpha ", selection = TextRange(6))
        marks = handleVaultRichTextChange(value, spaceValue, marks, pendingStyles)
        value = spaceValue
        assertEquals(1, marks.size)
        assertEquals(VaultStyleMark(0, 6, VaultInlineStyle.Bold), marks[0])

        // 4. Disable Bold without selecting text (collapsed cursor at index 6)
        val boldOff = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Bold)
        pendingStyles = boldOff.pendingStyles
        // Previous marks must NOT be modified
        assertEquals(marks, boldOff.marks)
        assertEquals(emptySet<VaultInlineStyle>(), pendingStyles)

        // 5. Type "Beta"
        val betaValue = TextFieldValue("Alpha Beta", selection = TextRange(10))
        marks = handleVaultRichTextChange(value, betaValue, marks, pendingStyles)
        value = betaValue

        // Expected: "Alpha " remains bold, "Beta" is not bold
        assertEquals(1, marks.size)
        assertEquals(0, marks[0].start)
        assertEquals(6, marks[0].end)
        assertEquals(VaultInlineStyle.Bold, marks[0].style)
    }

    @Test
    fun test2_textColorChangeAfterSpace() {
        // 1. Select red
        var value = TextFieldValue("", selection = TextRange(0))
        var marks = emptyList<VaultStyleMark>()
        var pendingStyles: Set<VaultInlineStyle>? = null

        val redOn = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.ColorRed)
        pendingStyles = redOn.pendingStyles
        assertEquals(setOf(VaultInlineStyle.ColorRed), pendingStyles)

        // 2. Type "Alpha"
        val alphaValue = TextFieldValue("Alpha", selection = TextRange(5))
        marks = handleVaultRichTextChange(value, alphaValue, marks, pendingStyles)
        value = alphaValue
        pendingStyles = null
        assertEquals(1, marks.size)
        assertEquals(VaultStyleMark(0, 5, VaultInlineStyle.ColorRed), marks[0])

        // 3. Press Space
        val spaceValue = TextFieldValue("Alpha ", selection = TextRange(6))
        marks = handleVaultRichTextChange(value, spaceValue, marks, pendingStyles)
        value = spaceValue
        assertEquals(1, marks.size)
        assertEquals(VaultStyleMark(0, 6, VaultInlineStyle.ColorRed), marks[0])

        // 4. Select white / clear color without highlighting text (collapsed at 6)
        val colorClear = clearVaultColorFromToolbar(value, marks, pendingStyles)
        pendingStyles = colorClear.pendingStyles
        // Previous marks must remain red
        assertEquals(marks, colorClear.marks)
        assertEquals(emptySet<VaultInlineStyle>(), pendingStyles)

        // 5. Type "Beta"
        val betaValue = TextFieldValue("Alpha Beta", selection = TextRange(10))
        marks = handleVaultRichTextChange(value, betaValue, marks, pendingStyles)
        value = betaValue

        // Expected: "Alpha " remains red, "Beta" is unstyled (default white)
        assertEquals(1, marks.size)
        assertEquals(0, marks[0].start)
        assertEquals(6, marks[0].end)
        assertEquals(VaultInlineStyle.ColorRed, marks[0].style)
    }

    @Test
    fun test3_combinedFormattingBoldItalicRedThenWhiteNormal() {
        var value = TextFieldValue("", selection = TextRange(0))
        var marks = emptyList<VaultStyleMark>()
        var pendingStyles: Set<VaultInlineStyle>? = null

        // 1. Enable Bold and Italic, select Red
        var update = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Bold)
        update = applyVaultStyleFromToolbar(value, marks, update.pendingStyles, VaultInlineStyle.Italic)
        update = applyVaultStyleFromToolbar(value, marks, update.pendingStyles, VaultInlineStyle.ColorRed)
        pendingStyles = update.pendingStyles
        assertEquals(setOf(VaultInlineStyle.Bold, VaultInlineStyle.Italic, VaultInlineStyle.ColorRed), pendingStyles)

        // 2. Type "First argument"
        val text1 = "First argument"
        val value1 = TextFieldValue(text1, selection = TextRange(text1.length))
        marks = handleVaultRichTextChange(value, value1, marks, pendingStyles)
        value = value1
        pendingStyles = null

        // 3. Press Space
        val text1Space = "First argument "
        val value1Space = TextFieldValue(text1Space, selection = TextRange(text1Space.length))
        marks = handleVaultRichTextChange(value, value1Space, marks, pendingStyles)
        value = value1Space

        // 4. Disable Bold and Italic, change color to white (clear color)
        update = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Bold)
        update = applyVaultStyleFromToolbar(value, marks, update.pendingStyles, VaultInlineStyle.Italic)
        update = clearVaultColorFromToolbar(value, marks, update.pendingStyles)
        pendingStyles = update.pendingStyles
        assertEquals(emptySet<VaultInlineStyle>(), pendingStyles)

        // Crucial: previous text marks MUST remain unchanged
        assertEquals(3, marks.size)
        assertTrue(marks.any { it.style == VaultInlineStyle.Bold && it.start == 0 && it.end == 15 })
        assertTrue(marks.any { it.style == VaultInlineStyle.Italic && it.start == 0 && it.end == 15 })
        assertTrue(marks.any { it.style == VaultInlineStyle.ColorRed && it.start == 0 && it.end == 15 })

        // 5. Type "Second argument"
        val fullText = "First argument Second argument"
        val fullValue = TextFieldValue(fullText, selection = TextRange(fullText.length))
        marks = handleVaultRichTextChange(value, fullValue, marks, pendingStyles)

        // Expected: "First argument " has red, bold, italic. "Second argument" (15..30) has NO marks.
        assertEquals(3, marks.size)
        marks.forEach { mark ->
            assertEquals(0, mark.start)
            assertEquals(15, mark.end)
        }
    }

    @Test
    fun test4_underline() {
        var value = TextFieldValue("", selection = TextRange(0))
        var marks = emptyList<VaultStyleMark>()
        var pendingStyles: Set<VaultInlineStyle>? = null

        // 1. Enable Underline
        var update = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Underline)
        pendingStyles = update.pendingStyles

        // 2. Type "Important"
        val val1 = TextFieldValue("Important", selection = TextRange(9))
        marks = handleVaultRichTextChange(value, val1, marks, pendingStyles)
        value = val1
        pendingStyles = null

        // 3. Press Space
        val valSpace = TextFieldValue("Important ", selection = TextRange(10))
        marks = handleVaultRichTextChange(value, valSpace, marks, pendingStyles)
        value = valSpace

        // 4. Disable Underline
        update = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Underline)
        pendingStyles = update.pendingStyles
        assertEquals(emptySet<VaultInlineStyle>(), pendingStyles)
        assertEquals(marks, update.marks)

        // 5. Type "explanation"
        val val2 = TextFieldValue("Important explanation", selection = TextRange(21))
        marks = handleVaultRichTextChange(value, val2, marks, pendingStyles)

        // Expected: "Important " is underlined (0..10), "explanation" (10..21) is not
        assertEquals(1, marks.size)
        assertEquals(0, marks[0].start)
        assertEquals(10, marks[0].end)
        assertEquals(VaultInlineStyle.Underline, marks[0].style)
    }

    @Test
    fun test5_repeatedFormattingChangesWithoutSelectingText() {
        var value = TextFieldValue("", selection = TextRange(0))
        var marks = emptyList<VaultStyleMark>()
        var pendingStyles: Set<VaultInlineStyle>? = null

        // Passage 1: Bold Blue "One "
        var update = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Bold)
        update = applyVaultStyleFromToolbar(value, marks, update.pendingStyles, VaultInlineStyle.ColorBlue)
        pendingStyles = update.pendingStyles

        var nextVal = TextFieldValue("One ", selection = TextRange(4))
        marks = handleVaultRichTextChange(value, nextVal, marks, pendingStyles)
        value = nextVal
        pendingStyles = null

        // Passage 2: Italic Green "Two " (Turn off Bold, switch color to Green, turn on Italic)
        update = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Bold)
        update = applyVaultStyleFromToolbar(value, marks, update.pendingStyles, VaultInlineStyle.ColorGreen)
        update = applyVaultStyleFromToolbar(value, marks, update.pendingStyles, VaultInlineStyle.Italic)
        pendingStyles = update.pendingStyles

        nextVal = TextFieldValue("One Two ", selection = TextRange(8))
        marks = handleVaultRichTextChange(value, nextVal, marks, pendingStyles)
        value = nextVal
        pendingStyles = null

        // Passage 3: Plain text "Three" (Turn off Italic, clear color)
        update = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Italic)
        update = clearVaultColorFromToolbar(value, marks, update.pendingStyles)
        pendingStyles = update.pendingStyles
        assertEquals(emptySet<VaultInlineStyle>(), pendingStyles)

        nextVal = TextFieldValue("One Two Three", selection = TextRange(13))
        marks = handleVaultRichTextChange(value, nextVal, marks, pendingStyles)

        // Verify each passage retains its original formatting
        // "One " (0..4): Bold, ColorBlue
        assertTrue(marks.any { it.style == VaultInlineStyle.Bold && it.start == 0 && it.end == 4 })
        assertTrue(marks.any { it.style == VaultInlineStyle.ColorBlue && it.start == 0 && it.end == 4 })

        // "Two " (4..8): Italic, ColorGreen
        assertTrue(marks.any { it.style == VaultInlineStyle.Italic && it.start == 4 && it.end == 8 })
        assertTrue(marks.any { it.style == VaultInlineStyle.ColorGreen && it.start == 4 && it.end == 8 })

        // "Three" (8..13): Unstyled (no marks covering 8..13)
        assertTrue(marks.none { it.end > 8 })
    }

    @Test
    fun test6_intentionalSelectionFormatting() {
        val text = "The quick brown fox jumps"
        var value = TextFieldValue(text, selection = TextRange(4, 9)) // selects "quick"
        var marks = listOf(VaultStyleMark(0, text.length, VaultInlineStyle.Italic))

        val update = applyVaultStyleFromToolbar(value, marks, null, VaultInlineStyle.Bold)

        // Selected range (4..9) gets Bold added, while surrounding text remains italic and untouched
        assertTrue(update.marks.any { it.style == VaultInlineStyle.Bold && it.start == 4 && it.end == 9 })
        assertTrue(update.marks.any { it.style == VaultInlineStyle.Italic && it.start == 0 && it.end == text.length })
    }

    @Test
    fun test7_cursorMovementPreservesFormattingBoundaries() {
        val text = "BoldWord NormalWord"
        var marks = listOf(VaultStyleMark(0, 8, VaultInlineStyle.Bold))

        // Position cursor between words (at offset 9, before "NormalWord")
        var value = TextFieldValue(text, selection = TextRange(9))
        var pendingStyles: Set<VaultInlineStyle>? = null

        // Enable Underline without selection at offset 9
        val update = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Underline)
        pendingStyles = update.pendingStyles
        assertEquals(setOf(VaultInlineStyle.Underline), pendingStyles)
        // Existing marks must be preserved
        assertEquals(marks, update.marks)

        // Insert "Inserted " at offset 9
        val newText = "BoldWord Inserted NormalWord"
        val newValue = TextFieldValue(newText, selection = TextRange(18))
        marks = handleVaultRichTextChange(value, newValue, marks, pendingStyles)

        // "BoldWord " (0..8) is still Bold only
        assertTrue(marks.any { it.style == VaultInlineStyle.Bold && it.start == 0 && it.end == 8 })
        // "Inserted " (9..18) is Underline
        assertTrue(marks.any { it.style == VaultInlineStyle.Underline && it.start == 9 && it.end == 18 })
        // "NormalWord" has no marks
        assertTrue(marks.none { it.start >= 18 })
    }

    @Test
    fun test8_saveCloseAndReopenPreservesFormatting() {
        val text = "RedTitle and normal description"
        val marks = listOf(
            VaultStyleMark(0, 8, VaultInlineStyle.Bold),
            VaultStyleMark(0, 8, VaultInlineStyle.ColorRed),
        )
        val doc = VaultRichTextDocument(text, marks, emptyList())
        val json = doc.toStorageJson()

        val parsed = parseVaultRichTextDocument(json)
        assertNotNull(parsed)
        assertEquals(text, parsed!!.text)
        assertEquals(2, parsed.styleMarks.size)
        assertTrue(parsed.styleMarks.any { it.style == VaultInlineStyle.Bold && it.start == 0 && it.end == 8 })
        assertTrue(parsed.styleMarks.any { it.style == VaultInlineStyle.ColorRed && it.start == 0 && it.end == 8 })
    }

    @Test
    fun test9_undoRedoPreservesFormattingState() {
        val text = "Initial"
        val snapshot1 = EditorHistorySnapshot(
            title = TextFieldValue("Title"),
            body = TextFieldValue(text, selection = TextRange(text.length)),
            styleMarks = listOf(VaultStyleMark(0, text.length, VaultInlineStyle.Bold)),
            noteLinks = emptyList(),
            pendingInlineStyles = null,
        )
        var history = EditorHistory(listOf(snapshot1))

        val snapshot2 = EditorHistorySnapshot(
            title = TextFieldValue("Title"),
            body = TextFieldValue("Initial text", selection = TextRange(12)),
            styleMarks = listOf(VaultStyleMark(0, 7, VaultInlineStyle.Bold)),
            noteLinks = emptyList(),
            pendingInlineStyles = emptySet(),
        )
        history = history.record(snapshot2)
        assertTrue(history.canUndo(snapshot2))

        val undoChange = history.undo(snapshot2)
        assertNotNull(undoChange)
        assertEquals(snapshot1.body.text, undoChange!!.snapshot.body.text)
        assertEquals(snapshot1.styleMarks, undoChange.snapshot.styleMarks)

        val redoChange = undoChange.history.redo(undoChange.snapshot)
        assertNotNull(redoChange)
        assertEquals(snapshot2.body.text, redoChange!!.snapshot.body.text)
        assertEquals(snapshot2.styleMarks, redoChange.snapshot.styleMarks)
    }

    @Test
    fun test10_arabicAndRtlTextFormattingBoundaries() {
        var value = TextFieldValue("", selection = TextRange(0))
        var marks = emptyList<VaultStyleMark>()
        var pendingStyles: Set<VaultInlineStyle>? = null

        // 1. Enable Bold and ColorRed
        var update = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Bold)
        update = applyVaultStyleFromToolbar(value, marks, update.pendingStyles, VaultInlineStyle.ColorRed)
        pendingStyles = update.pendingStyles

        // 2. Type Arabic text: "المقدمة الأولى"
        val arabicText = "المقدمة الأولى"
        val arabicVal = TextFieldValue(arabicText, selection = TextRange(arabicText.length))
        marks = handleVaultRichTextChange(value, arabicVal, marks, pendingStyles)
        value = arabicVal
        pendingStyles = null

        // 3. Press Space
        val arabicSpace = "المقدمة الأولى "
        val arabicSpaceVal = TextFieldValue(arabicSpace, selection = TextRange(arabicSpace.length))
        marks = handleVaultRichTextChange(value, arabicSpaceVal, marks, pendingStyles)
        value = arabicSpaceVal

        // 4. Disable Bold and select default color
        update = applyVaultStyleFromToolbar(value, marks, pendingStyles, VaultInlineStyle.Bold)
        update = clearVaultColorFromToolbar(value, marks, update.pendingStyles)
        pendingStyles = update.pendingStyles
        assertEquals(emptySet<VaultInlineStyle>(), pendingStyles)

        // Arabic text marks MUST remain intact
        assertEquals(2, marks.size)
        assertTrue(marks.any { it.style == VaultInlineStyle.Bold && it.start == 0 && it.end == arabicSpace.length })
        assertTrue(marks.any { it.style == VaultInlineStyle.ColorRed && it.start == 0 && it.end == arabicSpace.length })

        // 5. Type "نص عادي بدون تنسيق"
        val fullText = "المقدمة الأولى نص عادي بدون تنسيق"
        val fullVal = TextFieldValue(fullText, selection = TextRange(fullText.length))
        marks = handleVaultRichTextChange(value, fullVal, marks, pendingStyles)

        // Expected: "المقدمة الأولى " is Bold Red, remainder is unstyled
        assertEquals(2, marks.size)
        marks.forEach { mark ->
            assertEquals(0, mark.start)
            assertEquals(arabicSpace.length, mark.end)
        }
    }
}
