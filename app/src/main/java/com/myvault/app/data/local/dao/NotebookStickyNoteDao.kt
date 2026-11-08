package com.myvault.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.myvault.app.data.local.entity.NotebookStickyNoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NotebookStickyNoteDao {
    @Query("SELECT * FROM notebook_sticky_notes ORDER BY sortOrder ASC, createdAt ASC")
    fun observeAll(): Flow<List<NotebookStickyNoteEntity>>

    @Query("SELECT * FROM notebook_sticky_notes WHERE isProminent = 1 ORDER BY sortOrder ASC, createdAt ASC")
    fun observeProminent(): Flow<List<NotebookStickyNoteEntity>>

    @Query("SELECT * FROM notebook_sticky_notes ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getAll(): List<NotebookStickyNoteEntity>

    @Query("SELECT * FROM notebook_sticky_notes WHERE id = :id")
    suspend fun getById(id: String): NotebookStickyNoteEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM notebook_sticky_notes")
    suspend fun nextSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stickyNote: NotebookStickyNoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(stickyNotes: List<NotebookStickyNoteEntity>)

    @Query("DELETE FROM notebook_sticky_notes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM notebook_sticky_notes")
    suspend fun deleteAll()
}
