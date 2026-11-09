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
    fun getTokens(colorPreset: String, isDark: Boolean): StickyColorTokens {
        val normalized = colorPreset.normalizeNotebookStickyColor()
        return if (isDark) {
            when (normalized) {
                NOTEBOOK_STICKY_COLOR_SAGE -> StickyColorTokens(
                    background = Color(0xFF1B231E),
                    border = Color(0xFF5BA878).copy(alpha = 0.26f),
                    text = Color(0xFFEDF1F7),
                    textSecondary = Color(0xFF6FB78A),
                    iconTint = Color(0xFF6FB78A),
                    swatchColor = Color(0xFF5BA878),
                    displayName = "Sage green",
                )
                NOTEBOOK_STICKY_COLOR_BLUE -> StickyColorTokens(
                    background = Color(0xFF19212A),
                    border = Color(0xFF4F88E6).copy(alpha = 0.26f),
                    text = Color(0xFFEDF1F7),
                    textSecondary = Color(0xFF7AA5EB),
                    iconTint = Color(0xFF4F88E6),
                    swatchColor = Color(0xFF4F88E6),
                    displayName = "Light blue",
                )
                NOTEBOOK_STICKY_COLOR_PINK -> StickyColorTokens(
                    background = Color(0xFF241B20),
                    border = Color(0xFFD96B8A).copy(alpha = 0.26f),
                    text = Color(0xFFEDF1F7),
                    textSecondary = Color(0xFFDE7B96),
                    iconTint = Color(0xFFDE7B96),
                    swatchColor = Color(0xFFD96B8A),
                    displayName = "Muted pink",
                )
                NOTEBOOK_STICKY_COLOR_LAVENDER -> StickyColorTokens(
                    background = Color(0xFF201B26),
                    border = Color(0xFF9D7AE0).copy(alpha = 0.26f),
                    text = Color(0xFFEDF1F7),
                    textSecondary = Color(0xFFA98AE6),
                    iconTint = Color(0xFFA98AE6),
                    swatchColor = Color(0xFF9D7AE0),
                    displayName = "Lavender",
                )
                NOTEBOOK_STICKY_COLOR_PEACH -> StickyColorTokens(
                    background = Color(0xFF251E1A),
                    border = Color(0xFFDE8255).copy(alpha = 0.26f),
                    text = Color(0xFFEDF1F7),
                    textSecondary = Color(0xFFE59066),
                    iconTint = Color(0xFFE59066),
                    swatchColor = Color(0xFFDE8255),
                    displayName = "Soft peach",
                )
                else -> StickyColorTokens(
                    background = Color(0xFF23201A),
                    border = Color(0xFFD4A24C).copy(alpha = 0.26f),
                    text = Color(0xFFEDF1F7),
                    textSecondary = Color(0xFFC79848),
                    iconTint = Color(0xFFD4A24C),
                    swatchColor = Color(0xFFD4A24C),
                    displayName = "Soft yellow",
                )
            }
        } else {
            when (normalized) {
                NOTEBOOK_STICKY_COLOR_SAGE -> StickyColorTokens(
                    background = Color(0xFFF2F7F4),
                    border = Color(0xFF3F8C5C).copy(alpha = 0.22f),
                    text = Color(0xFF172238),
                    textSecondary = Color(0xFF2D6944),
                    iconTint = Color(0xFF3F8C5C),
                    swatchColor = Color(0xFF4FA06F),
                    displayName = "Sage green",
                )
                NOTEBOOK_STICKY_COLOR_BLUE -> StickyColorTokens(
                    background = Color(0xFFF2F6FC),
                    border = Color(0xFF4F88E6).copy(alpha = 0.22f),
                    text = Color(0xFF172238),
                    textSecondary = Color(0xFF2B58A0),
                    iconTint = Color(0xFF3D72C9),
                    swatchColor = Color(0xFF4F88E6),
                    displayName = "Light blue",
                )
                NOTEBOOK_STICKY_COLOR_PINK -> StickyColorTokens(
                    background = Color(0xFFFAF2F5),
                    border = Color(0xFFC04E6F).copy(alpha = 0.22f),
                    text = Color(0xFF172238),
                    textSecondary = Color(0xFF8F2E49),
                    iconTint = Color(0xFFB54162),
                    swatchColor = Color(0xFFC04E6F),
                    displayName = "Muted pink",
                )
                NOTEBOOK_STICKY_COLOR_LAVENDER -> StickyColorTokens(
                    background = Color(0xFFF7F3FB),
                    border = Color(0xFF7E54C9).copy(alpha = 0.22f),
                    text = Color(0xFF172238),
                    textSecondary = Color(0xFF563196),
                    iconTint = Color(0xFF7348BE),
                    swatchColor = Color(0xFF8860D4),
                    displayName = "Lavender",
                )
                NOTEBOOK_STICKY_COLOR_PEACH -> StickyColorTokens(
                    background = Color(0xFFFAF3F0),
                    border = Color(0xFFC56130).copy(alpha = 0.22f),
                    text = Color(0xFF172238),
                    textSecondary = Color(0xFF8E3C14),
                    iconTint = Color(0xFFB85423),
                    swatchColor = Color(0xFFC56130),
                    displayName = "Soft peach",
                )
                else -> StickyColorTokens(
                    background = Color(0xFFFBF8F1),
                    border = Color(0xFFB47A1F).copy(alpha = 0.22f),
                    text = Color(0xFF172238),
                    textSecondary = Color(0xFF8A5E17),
                    iconTint = Color(0xFFB47A1F),
                    swatchColor = Color(0xFFD4A24C),
                    displayName = "Soft yellow",
                )
            }
        }
    }
}
