package com.myvault.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notebook_sticky_notes",
    indices = [
        Index("isProminent", "sortOrder"),
        Index("sortOrder"),
        Index("updatedAt"),
    ],
)
data class NotebookStickyNoteEntity(
    @PrimaryKey val id: String,
    val text: String,
    val colorPreset: String = NOTEBOOK_STICKY_COLOR_YELLOW,
    val isProminent: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
)

const val NOTEBOOK_STICKY_COLOR_YELLOW = "yellow"
const val NOTEBOOK_STICKY_COLOR_SAGE = "sage"
const val NOTEBOOK_STICKY_COLOR_BLUE = "blue"
const val NOTEBOOK_STICKY_COLOR_PINK = "pink"
const val NOTEBOOK_STICKY_COLOR_LAVENDER = "lavender"
const val NOTEBOOK_STICKY_COLOR_PEACH = "peach"

val NotebookStickyColorPresets = listOf(
    NOTEBOOK_STICKY_COLOR_YELLOW,
    NOTEBOOK_STICKY_COLOR_SAGE,
    NOTEBOOK_STICKY_COLOR_BLUE,
    NOTEBOOK_STICKY_COLOR_PINK,
    NOTEBOOK_STICKY_COLOR_LAVENDER,
    NOTEBOOK_STICKY_COLOR_PEACH,
)

fun String?.normalizeNotebookStickyColor(): String =
    when (this?.lowercase()) {
        NOTEBOOK_STICKY_COLOR_SAGE -> NOTEBOOK_STICKY_COLOR_SAGE
        NOTEBOOK_STICKY_COLOR_BLUE -> NOTEBOOK_STICKY_COLOR_BLUE
        NOTEBOOK_STICKY_COLOR_PINK -> NOTEBOOK_STICKY_COLOR_PINK
        NOTEBOOK_STICKY_COLOR_LAVENDER -> NOTEBOOK_STICKY_COLOR_LAVENDER
        NOTEBOOK_STICKY_COLOR_PEACH -> NOTEBOOK_STICKY_COLOR_PEACH
        else -> NOTEBOOK_STICKY_COLOR_YELLOW
    }
