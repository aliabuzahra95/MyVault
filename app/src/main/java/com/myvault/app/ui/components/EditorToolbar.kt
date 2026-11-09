package com.myvault.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myvault.app.ui.theme.VaultShapes
import com.myvault.app.ui.theme.VaultThemeTokens

@Composable
fun EditorToolbar(
    modifier: Modifier = Modifier,
    tools: List<EditorTool> = EditorTool.entries,
    activeTools: Set<EditorTool> = emptySet(),
    disabledTools: Set<EditorTool> = emptySet(),
    isLiveMode: Boolean = false,
    isLiveToggleEnabled: Boolean = true,
    onLiveModeToggle: (() -> Unit)? = null,
    onToolClick: (EditorTool) -> Unit = {},
) {
    val colors = VaultThemeTokens.colors

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.elevated,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tools.forEach { tool ->
                    ToolbarIcon(
                        tool = tool,
                        active = tool in activeTools,
                        enabled = tool !in disabledTools,
                        onClick = { onToolClick(tool) },
                    )
                    if (tool == EditorTool.Dictation && onLiveModeToggle != null) {
                        LiveModeToggleChip(
                            isLive = isLiveMode,
                            enabled = isLiveToggleEnabled,
                            onClick = onLiveModeToggle,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveModeToggleChip(
    isLive: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = VaultThemeTokens.colors
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(4.dp),
        color = if (isLive) colors.accentSoft else colors.inset.copy(alpha = 0.5f),
        border = BorderStroke(
            0.5.dp,
            if (isLive) colors.accentBorder else colors.border.copy(alpha = 0.6f),
        ),
        modifier = Modifier
            .padding(start = 2.dp, end = 4.dp)
            .height(24.dp)
            .testTag("LiveModeToggle"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (isLive) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE53935)),
                )
            }
            Text(
                text = if (isLive) "LIVE" else "Live",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = if (isLive) FontWeight.Bold else FontWeight.Normal,
                ),
                color = when {
                    !enabled -> colors.textMuted.copy(alpha = 0.45f)
                    isLive -> colors.accent
                    else -> colors.textMuted
                },
            )
        }
    }
}

@Composable
private fun ToolbarIcon(tool: EditorTool, active: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = VaultThemeTokens.colors
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = 32.dp).testTag("EditorTool_${tool.name}"),
        color = if (active) colors.accentSoft else Color.Transparent,
        contentColor = when {
            !enabled -> colors.textMuted.copy(alpha = 0.45f)
            active -> colors.accent
            else -> colors.textSecondary
        },
        shape = VaultShapes.sm,
        border = if (active) BorderStroke(1.dp, colors.accentBorder) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (tool.isStyleToken) 8.dp else 7.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (tool.isStyleToken) {
                Text(tool.label, fontWeight = FontWeight.W700)
            } else {
                Icon(tool.icon, contentDescription = tool.label, modifier = Modifier.size(15.dp))
                if (tool.showLabel) {
                    Text(tool.label, fontWeight = FontWeight.W600)
                }
            }
        }
    }
}

private val EditorTool.isStyleToken: Boolean
    get() = this in setOf(EditorTool.Paragraph, EditorTool.Heading, EditorTool.Heading2, EditorTool.Heading3, EditorTool.Heading4)

enum class EditorTool(
    val label: String,
    val icon: ImageVector,
    val showLabel: Boolean = false,
) {
    Undo("Undo", Icons.AutoMirrored.Rounded.Undo),
    Redo("Redo", Icons.AutoMirrored.Rounded.Redo),
    Dictation("Dictate", Icons.Rounded.Mic),
    Paragraph("P", Icons.Rounded.Notes, true),
    Heading("H1", Icons.Rounded.Title, true),
    Heading2("H2", Icons.Rounded.Title, true),
    Heading3("H3", Icons.Rounded.Title, true),
    Heading4("H4", Icons.Rounded.Title, true),
    Bold("B", Icons.Rounded.FormatBold),
    Italic("I", Icons.Rounded.FormatItalic),
    Underline("U", Icons.Rounded.FormatUnderlined),
    TextColor("Color", Icons.Rounded.FormatColorText),
    BulletList("Bullets", Icons.AutoMirrored.Rounded.FormatListBulleted),
    NumberedList("Numbers", Icons.Rounded.FormatListNumbered),
    Quote("Quote", Icons.Rounded.FormatQuote),
    More("More formatting", Icons.Rounded.MoreHoriz),
    Checklist("Check", Icons.Rounded.CheckBox),
    Table("Table", Icons.Rounded.TableChart),
    Link("Link", Icons.Rounded.Link),
    Attachment("File", Icons.Rounded.AttachFile),
    Image("Image", Icons.Rounded.Image),
}

@Preview(name = "EditorToolbar Preview")
@Composable
private fun EditorToolbarPreview() {
    EditorToolbar(
        activeTools = setOf(EditorTool.Bold, EditorTool.Dictation),
        disabledTools = setOf(EditorTool.Undo),
        isLiveMode = true,
        onLiveModeToggle = {},
    )
}
