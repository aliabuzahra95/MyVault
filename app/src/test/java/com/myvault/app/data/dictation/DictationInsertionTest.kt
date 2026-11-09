package com.myvault.app.data.dictation

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.myvault.app.ui.screens.VaultInlineStyle
import com.myvault.app.ui.screens.VaultStyleMark
import com.myvault.app.ui.screens.handleVaultRichTextChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationInsertionTest {

    private fun simulateDictationInsertion(
        currentText: String,
        currentSelection: TextRange,
        transcribedText: String,
        marks: List<VaultStyleMark> = emptyList(),
        pendingStyles: Set<VaultInlineStyle>? = null,
    ): Pair<TextFieldValue, List<VaultStyleMark>> {
        val insertPos = currentSelection.min.coerceIn(0, currentText.length)
        val replaceEnd = currentSelection.max.coerceIn(insertPos, currentText.length)

        val cleanText = transcribedText.trim()
        val needsLeadingSpace = insertPos > 0 &&
            !currentText[insertPos - 1].isWhitespace() &&
            currentText[insertPos - 1] != '\n'

        val formattedText = if (needsLeadingSpace) " $cleanText" else cleanText

        val prefix = currentText.substring(0, insertPos)
        val suffix = currentText.substring(replaceEnd)
        val newText = prefix + formattedText + suffix
        val newCursorPos = prefix.length + formattedText.length

        val oldValue = TextFieldValue(text = currentText, selection = currentSelection)
        val newValue = TextFieldValue(text = newText, selection = TextRange(newCursorPos))

        val updatedMarks = handleVaultRichTextChange(
            oldValue = oldValue,
            newValue = newValue,
            marks = marks,
            pendingStyles = pendingStyles,
        )

        return newValue to updatedMarks
    }

    @Test
    fun insertionAtBeginningOfNotePreservesContent() {
        val initialText = "This is existing note content."
        val transcribed = "In the name of Allah,"

        val (resultValue, _) = simulateDictationInsertion(
            currentText = initialText,
            currentSelection = TextRange(0),
            transcribedText = transcribed,
        )

        assertEquals("In the name of Allah,This is existing note content.", resultValue.text)
        assertEquals(transcribed.length, resultValue.selection.start)
    }

    @Test
    fun insertionInMiddleOfParagraphAddsLeadingSpaceCorrectly() {
        val initialText = "Ibn Taymiyyah discusses the cosmological argument."
        val cursor = "Ibn Taymiyyah discusses".length // at offset 23 (after 'discusses')
        val transcribed = "and wajib al-wujud in detail,"

        val (resultValue, _) = simulateDictationInsertion(
            currentText = initialText,
            currentSelection = TextRange(cursor),
            transcribedText = transcribed,
        )

        val expected = "Ibn Taymiyyah discusses and wajib al-wujud in detail, the cosmological argument."
        assertEquals(expected, resultValue.text)
        assertEquals(cursor + 1 + transcribed.length, resultValue.selection.start)
    }

    @Test
    fun insertionAtEndOfNote() {
        val initialText = "Fundamental concept:"
        val cursor = initialText.length
        val transcribed = "dalil al-imkan and huduth."

        val (resultValue, _) = simulateDictationInsertion(
            currentText = initialText,
            currentSelection = TextRange(cursor),
            transcribedText = transcribed,
        )

        assertEquals("Fundamental concept: dalil al-imkan and huduth.", resultValue.text)
    }

    @Test
    fun insertionWithActiveSelectionReplacesSelectedText() {
        val initialText = "The concept of [REPLACE ME] is central."
        val selStart = initialText.indexOf("[REPLACE ME]")
        val selEnd = selStart + "[REPLACE ME]".length
        val transcribed = "wajib al-wujud"

        val (resultValue, _) = simulateDictationInsertion(
            currentText = initialText,
            currentSelection = TextRange(selStart, selEnd),
            transcribedText = transcribed,
        )

        assertEquals("The concept of wajib al-wujud is central.", resultValue.text)
    }

    @Test
    fun richTextFormattingPreservedAcrossDictationInsertion() {
        // "First phrase is **bolded**, second phrase is normal."
        val initialText = "First phrase is bolded, second phrase is normal."
        val boldMark = VaultStyleMark(start = 16, end = 22, style = VaultInlineStyle.Bold) // "bolded"

        // Insert at the end of the note: cursor at end
        val transcribed = "Final statement on tawhid."
        val (resultValue, updatedMarks) = simulateDictationInsertion(
            currentText = initialText,
            currentSelection = TextRange(initialText.length),
            transcribedText = transcribed,
            marks = listOf(boldMark),
        )

        // Bold mark should remain at 16..22
        assertEquals(1, updatedMarks.size)
        assertEquals(16, updatedMarks[0].start)
        assertEquals(22, updatedMarks[0].end)
        assertEquals(VaultInlineStyle.Bold, updatedMarks[0].style)
    }

    @Test
    fun richTextMarksAfterInsertionPointAreShiftedCorrectly() {
        // "Introductory note. Later word is **italic**."
        val initialText = "Introductory note. Later word is italic."
        val italicMark = VaultStyleMark(start = 33, end = 39, style = VaultInlineStyle.Italic) // "italic"

        // Insert at offset 18 (after "Introductory note.")
        val transcribed = "Discussion on sifat and huduth."
        val (resultValue, updatedMarks) = simulateDictationInsertion(
            currentText = initialText,
            currentSelection = TextRange(18),
            transcribedText = transcribed,
            marks = listOf(italicMark),
        )

        // The inserted text has length: 1 space + transcribed.length
        val delta = 1 + transcribed.length
        assertEquals(1, updatedMarks.size)
        assertEquals(33 + delta, updatedMarks[0].start)
        assertEquals(39 + delta, updatedMarks[0].end)
        assertEquals(VaultInlineStyle.Italic, updatedMarks[0].style)

        // The word at the shifted position must still be "italic"
        val shiftedWord = resultValue.text.substring(updatedMarks[0].start, updatedMarks[0].end)
        assertEquals("italic", shiftedWord)
    }

    @Test
    fun mixedArabicScriptTranscribedSafely() {
        val initialText = "The principle is: "
        val transcribed = "إنما الأعمال بالنيات"

        val (resultValue, _) = simulateDictationInsertion(
            currentText = initialText,
            currentSelection = TextRange(initialText.length),
            transcribedText = transcribed,
        )

        assertEquals("The principle is: إنما الأعمال بالنيات", resultValue.text)
        assertTrue(resultValue.text.contains("إنما الأعمال بالنيات"))
    }
}
