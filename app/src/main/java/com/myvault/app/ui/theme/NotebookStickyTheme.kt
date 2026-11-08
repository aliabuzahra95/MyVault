package com.myvault.app.ui.theme

import androidx.compose.runtime.Composable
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
    val swatchColor: Color,
    val displayName: String,
)

object NotebookStickyTheme {
    fun getTokens(colorPreset: String, isDark: Boolean): StickyColorTokens {
        val normalized = colorPreset.normalizeNotebookStickyColor()
        return if (isDark) {
            when (normalized) {
                NOTEBOOK_STICKY_COLOR_SAGE -> StickyColorTokens(
                    background = Color(0xFF1C2A22),
                    border = Color(0xFF2F4C3B),
                    text = Color(0xFFD6F3E0),
                    textSecondary = Color(0xFFA1CCA8),
                    swatchColor = Color(0xFFB8DAC3),
                    displayName = "Sage green",
                )
                NOTEBOOK_STICKY_COLOR_BLUE -> StickyColorTokens(
                    background = Color(0xFF1A2635),
                    border = Color(0xFF2E4663),
                    text = Color(0xFFD2E8FF),
                    textSecondary = Color(0xFF96BFEC),
                    swatchColor = Color(0xFFB5D4F1),
                    displayName = "Light blue",
                )
                NOTEBOOK_STICKY_COLOR_PINK -> StickyColorTokens(
                    background = Color(0xFF301D24),
                    border = Color(0xFF552E3B),
                    text = Color(0xFFFFD5E0),
                    textSecondary = Color(0xFFD699A8),
                    swatchColor = Color(0xFFF5BDCA),
                    displayName = "Muted pink",
                )
                NOTEBOOK_STICKY_COLOR_LAVENDER -> StickyColorTokens(
                    background = Color(0xFF261D33),
                    border = Color(0xFF473361),
                    text = Color(0xFFEADBFF),
                    textSecondary = Color(0xFFBEA1DF),
                    swatchColor = Color(0xFFD4BFF2),
                    displayName = "Lavender",
                )
                NOTEBOOK_STICKY_COLOR_PEACH -> StickyColorTokens(
                    background = Color(0xFF302019),
                    border = Color(0xFF553629),
                    text = Color(0xFFFFDFD0),
                    textSecondary = Color(0xFFD7A792),
                    swatchColor = Color(0xFFF9C8AF),
                    displayName = "Soft peach",
                )
                else -> StickyColorTokens(
                    background = Color(0xFF2C281B),
                    border = Color(0xFF4E462F),
                    text = Color(0xFFFFF3CE),
                    textSecondary = Color(0xFFD8C795),
                    swatchColor = Color(0xFFFBE8A6),
                    displayName = "Soft yellow",
                )
            }
        } else {
            when (normalized) {
                NOTEBOOK_STICKY_COLOR_SAGE -> StickyColorTokens(
                    background = Color(0xFFF0F6F2),
                    border = Color(0xFFCEE0D4),
                    text = Color(0xFF1B2E22),
                    textSecondary = Color(0xFF4C6654),
                    swatchColor = Color(0xFFB8DAC3),
                    displayName = "Sage green",
                )
                NOTEBOOK_STICKY_COLOR_BLUE -> StickyColorTokens(
                    background = Color(0xFFEFF5FB),
                    border = Color(0xFFC7DCF0),
                    text = Color(0xFF14293D),
                    textSecondary = Color(0xFF46617C),
                    swatchColor = Color(0xFFB5D4F1),
                    displayName = "Light blue",
                )
                NOTEBOOK_STICKY_COLOR_PINK -> StickyColorTokens(
                    background = Color(0xFFFDF0F3),
                    border = Color(0xFFF4D1D9),
                    text = Color(0xFF381B22),
                    textSecondary = Color(0xFF7A4A54),
                    swatchColor = Color(0xFFF5BDCA),
                    displayName = "Muted pink",
                )
                NOTEBOOK_STICKY_COLOR_LAVENDER -> StickyColorTokens(
                    background = Color(0xFFF5F0FB),
                    border = Color(0xFFDFD1F4),
                    text = Color(0xFF2D1B3D),
                    textSecondary = Color(0xFF66497F),
                    swatchColor = Color(0xFFD4BFF2),
                    displayName = "Lavender",
                )
                NOTEBOOK_STICKY_COLOR_PEACH -> StickyColorTokens(
                    background = Color(0xFFFFF2EB),
                    border = Color(0xFFF7D5C3),
                    text = Color(0xFF382014),
                    textSecondary = Color(0xFF7B523E),
                    swatchColor = Color(0xFFF9C8AF),
                    displayName = "Soft peach",
                )
                else -> StickyColorTokens(
                    background = Color(0xFFFEF9E7),
                    border = Color(0xFFF3E7BE),
                    text = Color(0xFF2C2408),
                    textSecondary = Color(0xFF6B5C2B),
                    swatchColor = Color(0xFFFBE8A6),
                    displayName = "Soft yellow",
                )
            }
        }
    }
}
