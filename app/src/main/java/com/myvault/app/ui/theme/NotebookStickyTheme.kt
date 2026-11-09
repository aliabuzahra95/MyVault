package com.myvault.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.myvault.app.data.local.entity.NOTEBOOK_STICKY_COLOR_BLUE
import com.myvault.app.data.local.entity.NOTEBOOK_STICKY_COLOR_LAVENDER
import com.myvault.app.data.local.entity.NOTEBOOK_STICKY_COLOR_PEACH
import com.myvault.app.data.local.entity.NOTEBOOK_STICKY_COLOR_PINK
import com.myvault.app.data.local.entity.NOTEBOOK_STICKY_COLOR_SAGE
import com.myvault.app.data.local.entity.NOTEBOOK_STICKY_COLOR_YELLOW
import com.myvault.app.data.local.entity.normalizeNotebookStickyColor

data class StickyColorTokens(
    val background: Color,
    val border: Color,
    val text: Color,
    val textSecondary: Color,
    val iconTint: Color,
    val swatchColor: Color,
    val displayName: String,
)

object NotebookStickyTheme {
    fun getTokens(
        colorPreset: String,
        isDark: Boolean,
        colors: VaultColors = if (isDark) DarkVaultColors else LightVaultColors,
    ): StickyColorTokens {
        val normalized = colorPreset.normalizeNotebookStickyColor()
        return if (isDark) {
            when (normalized) {
                NOTEBOOK_STICKY_COLOR_SAGE -> {
                    val accent = Color(0xFF6FB78A)
                    StickyColorTokens(
                        background = accent.copy(alpha = 0.10f),
                        border = accent.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = accent,
                        iconTint = accent,
                        swatchColor = accent,
                        displayName = "Sage green",
                    )
                }
                NOTEBOOK_STICKY_COLOR_BLUE -> {
                    val accent = colors.accent
                    StickyColorTokens(
                        background = colors.accentSoft,
                        border = accent.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = accent,
                        iconTint = accent,
                        swatchColor = accent,
                        displayName = "Light blue",
                    )
                }
                NOTEBOOK_STICKY_COLOR_PINK -> {
                    val accent = Color(0xFFD96B8A)
                    StickyColorTokens(
                        background = accent.copy(alpha = 0.10f),
                        border = accent.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = accent,
                        iconTint = accent,
                        swatchColor = accent,
                        displayName = "Muted pink",
                    )
                }
                NOTEBOOK_STICKY_COLOR_LAVENDER -> {
                    val accent = Color(0xFF9D7AE0)
                    StickyColorTokens(
                        background = accent.copy(alpha = 0.10f),
                        border = accent.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = accent,
                        iconTint = accent,
                        swatchColor = accent,
                        displayName = "Lavender",
                    )
                }
                NOTEBOOK_STICKY_COLOR_PEACH -> {
                    val accent = Color(0xFFDE8255)
                    StickyColorTokens(
                        background = accent.copy(alpha = 0.10f),
                        border = accent.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = accent,
                        iconTint = accent,
                        swatchColor = accent,
                        displayName = "Soft peach",
                    )
                }
                else -> {
                    // Exact Course sticky note match in dark mode
                    StickyColorTokens(
                        background = colors.warningSoft,
                        border = colors.warning.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = colors.warning,
                        iconTint = colors.warning,
                        swatchColor = colors.warning,
                        displayName = "Course gold",
                    )
                }
            }
        } else {
            when (normalized) {
                NOTEBOOK_STICKY_COLOR_SAGE -> {
                    val accent = Color(0xFF3F8C5C)
                    StickyColorTokens(
                        background = accent.copy(alpha = 0.08f),
                        border = accent.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = accent,
                        iconTint = accent,
                        swatchColor = accent,
                        displayName = "Sage green",
                    )
                }
                NOTEBOOK_STICKY_COLOR_BLUE -> {
                    val accent = colors.accent
                    StickyColorTokens(
                        background = colors.accentSoft,
                        border = accent.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = accent,
                        iconTint = accent,
                        swatchColor = accent,
                        displayName = "Light blue",
                    )
                }
                NOTEBOOK_STICKY_COLOR_PINK -> {
                    val accent = Color(0xFFB54162)
                    StickyColorTokens(
                        background = accent.copy(alpha = 0.08f),
                        border = accent.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = accent,
                        iconTint = accent,
                        swatchColor = accent,
                        displayName = "Muted pink",
                    )
                }
                NOTEBOOK_STICKY_COLOR_LAVENDER -> {
                    val accent = Color(0xFF7348BE)
                    StickyColorTokens(
                        background = accent.copy(alpha = 0.08f),
                        border = accent.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = accent,
                        iconTint = accent,
                        swatchColor = accent,
                        displayName = "Lavender",
                    )
                }
                NOTEBOOK_STICKY_COLOR_PEACH -> {
                    val accent = Color(0xFFB85423)
                    StickyColorTokens(
                        background = accent.copy(alpha = 0.08f),
                        border = accent.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = accent,
                        iconTint = accent,
                        swatchColor = accent,
                        displayName = "Soft peach",
                    )
                }
                else -> {
                    // Exact Course sticky note match in light mode
                    StickyColorTokens(
                        background = colors.warningSoft,
                        border = colors.warning.copy(alpha = 0.22f),
                        text = colors.text,
                        textSecondary = colors.warning,
                        iconTint = colors.warning,
                        swatchColor = colors.warning,
                        displayName = "Course gold",
                    )
                }
            }
        }
    }
}
