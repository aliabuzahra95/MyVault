package com.myvault.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myvault.app.data.local.entity.NOTEBOOK_STICKY_COLOR_YELLOW
import com.myvault.app.data.local.entity.NotebookStickyColorPresets
import com.myvault.app.data.local.entity.NotebookStickyNoteEntity
import com.myvault.app.ui.theme.NotebookStickyTheme
import com.myvault.app.ui.theme.VaultShapes
import com.myvault.app.ui.theme.VaultThemeTokens

@Composable
fun NotebookStickyNotesSection(
    notes: List<NotebookStickyNoteEntity>,
    onNewClick: () -> Unit,
    onViewAllClick: () -> Unit,
    onNoteClick: (NotebookStickyNoteEntity) -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = isSystemInDarkTheme(),
) {
    val colors = VaultThemeTokens.colors
    val prominentNotes = remember(notes) {
        val pinned = notes.filter { it.isProminent }
        if (pinned.isNotEmpty()) {
            pinned.take(4)
        } else {
            notes.take(2)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
    ) {
        // Section header with title, View All action, and + New button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Text(
                    text = "STICKY NOTES",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    ),
                    color = colors.textSecondary,
                )
                if (notes.isNotEmpty()) {
                    Text(
                        text = "· ${notes.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (notes.isNotEmpty()) {
                    TextButton(
                        onClick = onViewAllClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 28.dp, minWidth = 1.dp),
                    ) {
                        Text(
                            text = "View all",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accent,
                        )
                    }
                }
                IconButton(
                    onClick = onNewClick,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "New sticky note",
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Sticky cards layout
        if (notes.isEmpty()) {
            // Elegant, welcoming placeholder for adding the first sticky note
            Surface(
                onClick = onNewClick,
                shape = RoundedCornerShape(12.dp),
                color = colors.elevated,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PostAdd,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Add a quick sticky note...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                    )
                }
            }
        } else if (prominentNotes.size == 1) {
            // Single prominent note: full-width card with natural expansion
            NotebookStickyCard(
                note = prominentNotes[0],
                onClick = { onNoteClick(prominentNotes[0]) },
                isDark = isDark,
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (prominentNotes.size == 2) {
            // Two prominent notes: side-by-side 2-column layout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NotebookStickyCard(
                    note = prominentNotes[0],
                    onClick = { onNoteClick(prominentNotes[0]) },
                    isDark = isDark,
                    modifier = Modifier.weight(1f),
                )
                NotebookStickyCard(
                    note = prominentNotes[1],
                    onClick = { onNoteClick(prominentNotes[1]) },
                    isDark = isDark,
                    modifier = Modifier.weight(1f),
                )
            }
        } else if (prominentNotes.size == 3) {
            // Three prominent notes: row 1 (2 cards), row 2 (1 card)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NotebookStickyCard(
                        note = prominentNotes[0],
                        onClick = { onNoteClick(prominentNotes[0]) },
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                    )
                    NotebookStickyCard(
                        note = prominentNotes[1],
                        onClick = { onNoteClick(prominentNotes[1]) },
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                    )
                }
                NotebookStickyCard(
                    note = prominentNotes[2],
                    onClick = { onNoteClick(prominentNotes[2]) },
                    isDark = isDark,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            // Four prominent notes: row 1 (2 cards), row 2 (2 cards)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NotebookStickyCard(
                        note = prominentNotes[0],
                        onClick = { onNoteClick(prominentNotes[0]) },
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                    )
                    NotebookStickyCard(
                        note = prominentNotes[1],
                        onClick = { onNoteClick(prominentNotes[1]) },
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NotebookStickyCard(
                        note = prominentNotes[2],
                        onClick = { onNoteClick(prominentNotes[2]) },
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                    )
                    NotebookStickyCard(
                        note = prominentNotes[3],
                        onClick = { onNoteClick(prominentNotes[3]) },
                        isDark = isDark,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun NotebookStickyCard(
    note: NotebookStickyNoteEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = isSystemInDarkTheme(),
    showPinIndicator: Boolean = false,
) {
    val tokens = NotebookStickyTheme.getTokens(note.colorPreset, isDark)

    Surface(
        onClick = onClick,
        shape = VaultShapes.sm,
        color = tokens.background,
        border = BorderStroke(1.dp, tokens.border),
        modifier = modifier.defaultMinSize(minHeight = 70.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.StickyNote2,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = tokens.iconTint,
            )
            Text(
                text = note.text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.5.sp,
                ),
                color = tokens.text,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f),
            )
            if (showPinIndicator && note.isProminent) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = "Pinned note",
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
fun NotebookStickyFormModal(
    title: String,
    initialText: String,
    initialColorPreset: String,
    initialIsProminent: Boolean,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (text: String, colorPreset: String, isProminent: Boolean) -> Unit,
    destructiveLabel: String? = null,
    onDestructive: (() -> Unit)? = null,
    isDark: Boolean = isSystemInDarkTheme(),
) {
    var text by remember { mutableStateOf(initialText) }
    var colorPreset by remember { mutableStateOf(initialColorPreset.ifBlank { NOTEBOOK_STICKY_COLOR_YELLOW }) }
    var isProminent by remember { mutableStateOf(initialIsProminent) }

    val colors = VaultThemeTokens.colors

    VaultFormModal(
        title = title,
        confirmLabel = confirmLabel,
        enabled = text.isNotBlank(),
        icon = Icons.Rounded.StickyNote2,
        onDismiss = onDismiss,
        onConfirm = { onConfirm(text, colorPreset, isProminent) },
        destructiveLabel = destructiveLabel,
        onDestructive = onDestructive,
    ) {
        // Refined, well-proportioned multiline note input
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.inset,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                textStyle = TextStyle(
                    color = colors.text,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                ),
                cursorBrush = SolidColor(colors.accent),
                minLines = 3,
                maxLines = 8,
                decorationBox = { innerTextField ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (text.isEmpty()) {
                            Text(
                                text = "Write a note or reflection...",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                ),
                                color = colors.textMuted,
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Preset colour swatches selection (6 options)
        Text(
            text = "Colour",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
            ),
            color = colors.textSecondary,
            modifier = Modifier.padding(bottom = 6.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NotebookStickyColorPresets.forEach { preset ->
                val tokens = NotebookStickyTheme.getTokens(preset, isDark)
                val isSelected = colorPreset.equals(preset, ignoreCase = true)

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(tokens.swatchColor)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) colors.accent else tokens.border,
                            shape = CircleShape,
                        )
                        .clickable { colorPreset = preset },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = tokens.displayName,
                            tint = if (preset.equals(NOTEBOOK_STICKY_COLOR_YELLOW, ignoreCase = true)) {
                                if (isDark) Color(0xFF1B1B1B) else Color(0xFF202020)
                            } else {
                                Color.White
                            },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Prominence switch with strictly constrained, responsive text layout
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isProminent = !isProminent }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = if (isProminent) colors.accent else colors.textMuted,
                        modifier = Modifier.size(17.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Keep at top of Notebook",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                            ),
                            color = colors.text,
                        )
                        Text(
                            text = "Displays this note prominently on the main screen",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            ),
                            color = colors.textMuted,
                        )
                    }
                }
                Switch(
                    checked = isProminent,
                    onCheckedChange = { isProminent = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = colors.accent,
                    ),
                )
            }
        }
    }
}

@Composable
fun NotebookStickyNotesViewAllModal(
    notes: List<NotebookStickyNoteEntity>,
    onDismiss: () -> Unit,
    onNewNoteClick: () -> Unit,
    onNoteClick: (NotebookStickyNoteEntity) -> Unit,
    onToggleProminence: (String) -> Unit,
    onMoveNote: (id: String, delta: Int) -> Unit,
    onDeleteNote: (NotebookStickyNoteEntity) -> Unit,
    isDark: Boolean = isSystemInDarkTheme(),
) {
    val colors = VaultThemeTokens.colors

    VaultModal(
        title = "Muslim Notebook Sticky Notes",
        subtitle = "${notes.size} note${if (notes.size == 1) "" else "s"} · Tap to edit, pin to display at top",
        icon = Icons.Rounded.StickyNote2,
        onDismiss = onDismiss,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Collection",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textSecondary,
            )
            TextButton(
                onClick = onNewNoteClick,
                modifier = Modifier.height(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = colors.accent,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "New note",
                    color = colors.accent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }
        }

        if (notes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No sticky notes yet. Create your first note above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(notes, key = { _, note -> note.id }) { index, note ->
                    val tokens = NotebookStickyTheme.getTokens(note.colorPreset, isDark)

                    Surface(
                        shape = VaultShapes.sm,
                        color = tokens.background,
                        border = BorderStroke(1.dp, tokens.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                        ) {
                            // Top row: Prominence indicator and toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.StickyNote2,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = tokens.iconTint,
                                    )
                                    Text(
                                        text = tokens.displayName,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textSecondary,
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onToggleProminence(note.id) }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = if (note.isProminent) "Unpin" else "Pin to top",
                                        tint = if (note.isProminent) colors.accent else tokens.textSecondary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = if (note.isProminent) "Top" else "Pin",
                                        fontSize = 11.sp,
                                        fontWeight = if (note.isProminent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (note.isProminent) colors.accent else tokens.textSecondary,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Note text (full contents, no truncation)
                            Text(
                                text = note.text,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.sp,
                                    lineHeight = 18.5.sp,
                                ),
                                color = tokens.text,
                                maxLines = Int.MAX_VALUE,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNoteClick(note) },
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Bottom actions: reorder, edit, delete
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    // Move Up
                                    IconButton(
                                        onClick = { onMoveNote(note.id, -1) },
                                        enabled = index > 0,
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowUpward,
                                            contentDescription = "Move up",
                                            tint = if (index > 0) tokens.textSecondary else tokens.textSecondary.copy(alpha = 0.3f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    // Move Down
                                    IconButton(
                                        onClick = { onMoveNote(note.id, 1) },
                                        enabled = index < notes.lastIndex,
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDownward,
                                            contentDescription = "Move down",
                                            tint = if (index < notes.lastIndex) tokens.textSecondary else tokens.textSecondary.copy(alpha = 0.3f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IconButton(
                                        onClick = { onNoteClick(note) },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit",
                                            tint = tokens.textSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteNote(note) },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete",
                                            tint = colors.warning,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// Previews for Offline Visual Verification
// ==========================================

private val sampleStickyNotes = listOf(
    NotebookStickyNoteEntity(
        id = "1",
        text = "Reflect deeply on Surah Al-Kahf verses 9-26 before writing the next article draft.",
        colorPreset = "yellow",
        isProminent = true,
        sortOrder = 0,
        createdAt = 1000L,
        updatedAt = 1000L,
    ),
    NotebookStickyNoteEntity(
        id = "2",
        text = "قال ابن القيّم رحمه الله: القلب يمرض كما يمرض البدن، وشفاؤه في التوبة والحمية، ويصدأ كما تصدأ المرآة، وجلاؤه بالذكر.",
        colorPreset = "sage",
        isProminent = true,
        sortOrder = 1,
        createdAt = 1001L,
        updatedAt = 1001L,
    ),
    NotebookStickyNoteEntity(
        id = "3",
        text = "Key questions to address in intellectual reflections piece:\n- How did classical scholars synthesize reason and revelation?\n- What are the core linguistic principles in Muqaddimat Ibn Khaldun?",
        colorPreset = "blue",
        isProminent = true,
        sortOrder = 2,
        createdAt = 1002L,
        updatedAt = 1002L,
    ),
    NotebookStickyNoteEntity(
        id = "4",
        text = "Check citations in Taj al-Arus regarding the root ق-و-م and compare with Lisan al-Arab.",
        colorPreset = "peach",
        isProminent = true,
        sortOrder = 3,
        createdAt = 1003L,
        updatedAt = 1003L,
    ),
)

@Preview(name = "Notebook Sticky Notes - Two Prominent Cards (Light)")
@Composable
private fun NotebookStickyNotesTwoCardsLightPreview() {
    VaultComponentPreview(dark = false) {
        NotebookStickyNotesSection(
            notes = sampleStickyNotes.take(2),
            onNewClick = {},
            onViewAllClick = {},
            onNoteClick = {},
            isDark = false,
        )
    }
}

@Preview(name = "Notebook Sticky Notes - Two Prominent Cards (Dark)")
@Composable
private fun NotebookStickyNotesTwoCardsDarkPreview() {
    VaultComponentPreview(dark = true) {
        NotebookStickyNotesSection(
            notes = sampleStickyNotes.take(2),
            onNewClick = {},
            onViewAllClick = {},
            onNoteClick = {},
            isDark = true,
        )
    }
}

@Preview(name = "Notebook Sticky Notes - Four Prominent Cards (Light)")
@Composable
private fun NotebookStickyNotesFourCardsLightPreview() {
    VaultComponentPreview(dark = false) {
        NotebookStickyNotesSection(
            notes = sampleStickyNotes,
            onNewClick = {},
            onViewAllClick = {},
            onNoteClick = {},
            isDark = false,
        )
    }
}

@Preview(name = "Notebook Sticky Notes - Four Prominent Cards (Dark)")
@Composable
private fun NotebookStickyNotesFourCardsDarkPreview() {
    VaultComponentPreview(dark = true) {
        NotebookStickyNotesSection(
            notes = sampleStickyNotes,
            onNewClick = {},
            onViewAllClick = {},
            onNoteClick = {},
            isDark = true,
        )
    }
}

@Preview(name = "Notebook Sticky Notes - Empty Collection (Light)")
@Composable
private fun NotebookStickyNotesEmptyLightPreview() {
    VaultComponentPreview(dark = false) {
        NotebookStickyNotesSection(
            notes = emptyList(),
            onNewClick = {},
            onViewAllClick = {},
            onNoteClick = {},
            isDark = false,
        )
    }
}

@Preview(name = "Notebook Sticky Notes - Empty Collection (Dark)")
@Composable
private fun NotebookStickyNotesEmptyDarkPreview() {
    VaultComponentPreview(dark = true) {
        NotebookStickyNotesSection(
            notes = emptyList(),
            onNewClick = {},
            onViewAllClick = {},
            onNoteClick = {},
            isDark = true,
        )
    }
}

