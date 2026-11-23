package com.myvault.app.data.repository

import com.myvault.app.data.local.entity.FOLDER_MODE_STUDY
import com.myvault.app.data.local.entity.FolderEntity
import com.myvault.app.data.local.entity.NoteEntity

internal fun List<FolderEntity>.isActiveFolderInMode(folderId: String, mode: String): Boolean {
    val folders = associateBy { it.id }
    val visited = mutableSetOf<String>()
    var current: String? = folderId
    while (current != null) {
        val folder = folders[current] ?: return false
        if (!visited.add(current) || folder.mode != mode || folder.deletedAt != null) return false
        current = folder.parentId
    }
    return true
}

internal fun checkedNoteSelection(
    ids: List<String>,
    mode: String,
    folders: List<FolderEntity>,
    notes: List<NoteEntity>,
): List<NoteEntity> {
    require(ids.isNotEmpty())
    val byId = notes.associateBy { it.id }
    return ids.distinct().map { id ->
        val note = byId[id]
        check(note != null && note.deletedAt == null &&
            (note.folderId?.let { folders.isActiveFolderInMode(it, mode) } ?: (mode == FOLDER_MODE_STUDY))
        ) { "A selected note is no longer available in this workspace." }
        note
    }
}

internal fun requireCompleteNoteTrees(selected: List<NoteEntity>, selectedIds: Set<String>, notes: List<NoteEntity>) {
    val children = notes.groupBy { it.parentNoteId }
    check(selected.none { note -> children[note.id].orEmpty().any { it.id !in selectedIds } }) {
        "Select all subnotes of each selected parent note, then try again."
    }
}
