package com.myvault.app.data.repository

import com.myvault.app.data.local.dao.NotebookStickyNoteDao
import com.myvault.app.data.local.entity.NotebookStickyNoteEntity
import com.myvault.app.data.local.entity.normalizeNotebookStickyColor
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotebookStickyNoteRepository @Inject constructor(
    private val stickyNoteDao: NotebookStickyNoteDao,
) {
    fun observeAll(): Flow<List<NotebookStickyNoteEntity>> = stickyNoteDao.observeAll()

    fun observeProminent(): Flow<List<NotebookStickyNoteEntity>> = stickyNoteDao.observeProminent()

    suspend fun getAll(): List<NotebookStickyNoteEntity> = stickyNoteDao.getAll()

    suspend fun getById(id: String): NotebookStickyNoteEntity? = stickyNoteDao.getById(id)

    suspend fun create(
        text: String,
        colorPreset: String = "yellow",
        isProminent: Boolean = false,
    ): NotebookStickyNoteEntity {
        val now = System.currentTimeMillis()
        val nextOrder = stickyNoteDao.nextSortOrder()
        val entity = NotebookStickyNoteEntity(
            id = UUID.randomUUID().toString(),
            text = text,
            colorPreset = colorPreset.normalizeNotebookStickyColor(),
            isProminent = isProminent,
            sortOrder = nextOrder,
            createdAt = now,
            updatedAt = now,
        )
        stickyNoteDao.upsert(entity)
        return entity
    }

    suspend fun update(
        id: String,
        text: String,
        colorPreset: String,
        isProminent: Boolean? = null,
    ): NotebookStickyNoteEntity? {
        val existing = stickyNoteDao.getById(id) ?: return null
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            text = text,
            colorPreset = colorPreset.normalizeNotebookStickyColor(),
            isProminent = isProminent ?: existing.isProminent,
            // sortOrder is explicitly preserved so editing never disrupts arrangement
            sortOrder = existing.sortOrder,
            updatedAt = now,
        )
        stickyNoteDao.upsert(updated)
        return updated
    }

    suspend fun toggleProminence(id: String): Boolean {
        val existing = stickyNoteDao.getById(id) ?: return false
        val newProminence = !existing.isProminent
        stickyNoteDao.upsert(existing.copy(isProminent = newProminence, updatedAt = System.currentTimeMillis()))
        return newProminence
    }

    suspend fun setProminent(id: String, isProminent: Boolean) {
        val existing = stickyNoteDao.getById(id) ?: return
        stickyNoteDao.upsert(existing.copy(isProminent = isProminent, updatedAt = System.currentTimeMillis()))
    }

    suspend fun delete(id: String) {
        stickyNoteDao.deleteById(id)
    }

    suspend fun moveItem(id: String, delta: Int) {
        val all = stickyNoteDao.getAll().toMutableList()
        val currentIndex = all.indexOfFirst { it.id == id }
        if (currentIndex < 0) return
        val targetIndex = (currentIndex + delta).coerceIn(0, all.lastIndex)
        if (currentIndex == targetIndex) return

        val item = all.removeAt(currentIndex)
        all.add(targetIndex, item)

        val updated = all.mapIndexed { index, note ->
            note.copy(sortOrder = index)
        }
        stickyNoteDao.upsertAll(updated)
    }

    suspend fun reorder(orderedIds: List<String>) {
        val all = stickyNoteDao.getAll().associateBy { it.id }
        val updated = orderedIds.mapNotNull { id -> all[id] }.mapIndexed { index, note ->
            note.copy(sortOrder = index)
        }
        if (updated.isNotEmpty()) {
            stickyNoteDao.upsertAll(updated)
        }
    }
}
