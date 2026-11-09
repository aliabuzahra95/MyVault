package com.myvault.app.data.dictation

import com.myvault.app.ui.screens.VaultInlineStyle
import com.myvault.app.ui.screens.VaultRichTextDocument
import com.myvault.app.ui.screens.VaultStyleMark

/**
 * Parses markdown-structured text returned by the intelligent note structuring engine
 * into a native [VaultRichTextDocument] with appropriate [VaultStyleMark] spans.
 *
 * Supported formatting:
 * - `# Heading 1` -> [VaultInlineStyle.Heading]
 * - `## Heading 2` -> [VaultInlineStyle.Heading2]
 * - `### Heading 3` -> [VaultInlineStyle.Heading3]
 * - `#### Heading 4` -> [VaultInlineStyle.Heading4]
 * - `- Bullet` or `* Bullet` -> Converted to native bullet prefix `• `
 * - `1. Item` -> Preserved numbered list item
 * - `**Bold text**` -> [VaultInlineStyle.Bold]
 * - `*Italic text*` -> [VaultInlineStyle.Italic]
 * - `__Underline text__` -> [VaultInlineStyle.Underline]
 * - `> Quote text` -> [VaultInlineStyle.Quote]
 */
object DictationMarkdownParser {

    private const val BULLET_PREFIX = "\u2022 "

    fun parse(markdown: String): VaultRichTextDocument {
        if (markdown.isBlank()) {
            return VaultRichTextDocument(text = "", styleMarks = emptyList())
        }

        val marks = mutableListOf<VaultStyleMark>()
        val output = StringBuilder()

        val rawLines = markdown.lines()
        rawLines.forEachIndexed { index, rawLine ->
            if (index > 0) output.append('\n')
            val lineStart = output.length

            val trimmed = rawLine.trim()
            val (processedLine, lineStyle) = when {
                trimmed.startsWith("#### ") -> trimmed.removePrefix("#### ").trim() to VaultInlineStyle.Heading4
                trimmed.startsWith("### ") -> trimmed.removePrefix("### ").trim() to VaultInlineStyle.Heading3
                trimmed.startsWith("## ") -> trimmed.removePrefix("## ").trim() to VaultInlineStyle.Heading2
                trimmed.startsWith("# ") -> trimmed.removePrefix("# ").trim() to VaultInlineStyle.Heading
                trimmed.startsWith("> ") -> trimmed.removePrefix("> ").trim() to VaultInlineStyle.Quote
                trimmed.startsWith("- ") -> (BULLET_PREFIX + trimmed.removePrefix("- ").trim()) to null
                trimmed.startsWith("* ") -> (BULLET_PREFIX + trimmed.removePrefix("* ").trim()) to null
                trimmed.startsWith("• ") -> trimmed to null
                else -> rawLine to null
            }

            appendInlineMarkdown(processedLine, output, marks)
            val lineEnd = output.length

            if (lineStyle != null && lineEnd > lineStart) {
                marks.add(VaultStyleMark(start = lineStart, end = lineEnd, style = lineStyle))
            }
        }

        val text = output.toString()
        val sanitizedMarks = sanitizeMarks(marks, text.length)
        return VaultRichTextDocument(text = text, styleMarks = sanitizedMarks)
    }

    private fun appendInlineMarkdown(
        input: String,
        output: StringBuilder,
        marks: MutableList<VaultStyleMark>,
    ) {
        var i = 0
        while (i < input.length) {
            when {
                // Bold: **text**
                input.startsWith("**", i) -> {
                    val end = input.indexOf("**", i + 2)
                    if (end > i + 1) {
                        val start = output.length
                        val boldContent = input.substring(i + 2, end)
                        output.append(boldContent)
                        if (boldContent.isNotEmpty()) {
                            marks.add(VaultStyleMark(start = start, end = output.length, style = VaultInlineStyle.Bold))
                        }
                        i = end + 2
                    } else {
                        output.append(input[i++])
                    }
                }
                // Underline: __text__
                input.startsWith("__", i) -> {
                    val end = input.indexOf("__", i + 2)
                    if (end > i + 1) {
                        val start = output.length
                        val underlineContent = input.substring(i + 2, end)
                        output.append(underlineContent)
                        if (underlineContent.isNotEmpty()) {
                            marks.add(VaultStyleMark(start = start, end = output.length, style = VaultInlineStyle.Underline))
                        }
                        i = end + 2
                    } else {
                        output.append(input[i++])
                    }
                }
                // Italic: *text* (single asterisk)
                input[i] == '*' && (i + 1 < input.length && input[i + 1] != '*') -> {
                    val end = input.indexOf('*', i + 1)
                    if (end > i) {
                        val start = output.length
                        val italicContent = input.substring(i + 1, end)
                        output.append(italicContent)
                        if (italicContent.isNotEmpty()) {
                            marks.add(VaultStyleMark(start = start, end = output.length, style = VaultInlineStyle.Italic))
                        }
                        i = end + 1
                    } else {
                        output.append(input[i++])
                    }
                }
                else -> {
                    output.append(input[i++])
                }
            }
        }
    }

    private fun sanitizeMarks(marks: List<VaultStyleMark>, textLength: Int): List<VaultStyleMark> {
        return marks.mapNotNull { mark ->
            val s = mark.start.coerceIn(0, textLength)
            val e = mark.end.coerceIn(s, textLength)
            if (e > s) VaultStyleMark(start = s, end = e, style = mark.style) else null
        }
    }
}
