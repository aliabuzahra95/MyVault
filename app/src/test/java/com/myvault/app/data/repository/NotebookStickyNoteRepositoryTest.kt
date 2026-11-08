package com.myvault.app.data.repository

import com.myvault.app.data.local.dao.NotebookStickyNoteDao
import com.myvault.app.data.local.entity.NotebookStickyNoteEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NotebookStickyNoteRepositoryTest {

    private lateinit var fakeDao: FakeNotebookStickyNoteDao
    private lateinit var repository: NotebookStickyNoteRepository

    @Before
    fun setup() {
        fakeDao = FakeNotebookStickyNoteDao()
        repository = NotebookStickyNoteRepository(fakeDao)
    }

    @Test
    fun `create sticky note stores text, color preset, and assigned order`() = runBlocking {
        val note = repository.create(
            text = "Reflections on Surah Al-Kahf",
            colorPreset = "sage",
            isProminent = true,
        )

        assertNotNull(note.id)
        assertEquals("Reflections on Surah Al-Kahf", note.text)
        assertEquals("sage", note.colorPreset)
        assertTrue(note.isProminent)
        assertEquals(0, note.sortOrder)

        val retrieved = repository.getById(note.id)
        assertEquals(note, retrieved)
    }

    @Test
    fun `editing an older note preserves its sort order and prominence`() = runBlocking {
        val note1 = repository.create("First prominent note", "yellow", isProminent = true)
        val note2 = repository.create("Second prominent note", "blue", isProminent = true)
        val note3 = repository.create("Third ordinary note", "pink", isProminent = false)

        val originalOrder1 = note1.sortOrder
        val originalOrder2 = note2.sortOrder

        // Edit the first note later in time
        val updated1 = repository.update(
            id = note1.id,
            text = "Updated First prominent note with more reflections",
            colorPreset = "lavender",
        )

        assertNotNull(updated1)
        assertEquals("Updated First prominent note with more reflections", updated1?.text)
        assertEquals("lavender", updated1?.colorPreset)
        assertEquals(originalOrder1, updated1?.sortOrder)
        assertTrue(updated1!!.isProminent)

        // Verify that the order of all notes remains unchanged
        val all = repository.getAll()
        assertEquals(note1.id, all[0].id)
        assertEquals(note2.id, all[1].id)
        assertEquals(note3.id, all[2].id)
        assertEquals(originalOrder1, all[0].sortOrder)
        assertEquals(originalOrder2, all[1].sortOrder)
    }

    @Test
    fun `toggle prominence toggles isProminent flag without affecting sort order`() = runBlocking {
        val note = repository.create("Note for quick toggle", "peach", isProminent = false)
        assertFalse(note.isProminent)

        val newProminence = repository.toggleProminence(note.id)
        assertTrue(newProminence)

        val updated = repository.getById(note.id)
        assertTrue(updated!!.isProminent)
        assertEquals(note.sortOrder, updated.sortOrder)

        val toggledBack = repository.toggleProminence(note.id)
        assertFalse(toggledBack)
        assertFalse(repository.getById(note.id)!!.isProminent)
    }

    @Test
    fun `sticky notes support unrestricted text length and multiple paragraphs without truncation`() = runBlocking {
        val longContent = buildString {
            append("## Research Draft: Methodology of Classical Exegesis\n\n")
            append("1. Primary textual analysis of foundational Quranic vocabulary.\n")
            append("2. Cross-referencing hadith attestations and classical lexicography (Lisan al-Arab, Taj al-Arus).\n")
            append("3. Comparing positions between al-Tabari, al-Qurtubi, and Ibn Kathir.\n\n")
            repeat(100) { index ->
                append("Paragraph $index: Extended academic contemplation and synthetic analysis of textual variants and thematic coherence in early Islamic discourse.\n\n")
            }
            append("Conclusion: The linguistic and thematic integrity remains absolute.")
        }

        val note = repository.create(longContent, "yellow", isProminent = false)

        val retrieved = repository.getById(note.id)
        assertNotNull(retrieved)
        assertEquals(longContent, retrieved?.text)
        assertTrue("Content must be over 5000 characters without truncation", retrieved!!.text.length > 5000)
    }

    @Test
    fun `delete removes note by ID`() = runBlocking {
        val note = repository.create("Disposable note", "yellow")
        assertEquals(1, repository.getAll().size)

        repository.delete(note.id)
        assertEquals(0, repository.getAll().size)
    }

    @Test
    fun `moveItem reorders adjacent sticky notes`() = runBlocking {
        val n1 = repository.create("A", "yellow")
        val n2 = repository.create("B", "sage")
        val n3 = repository.create("C", "blue")

        // Move B up (delta = -1) -> should become [B, A, C]
        repository.moveItem(n2.id, -1)

        val reordered = repository.getAll()
        assertEquals("B", reordered[0].text)
        assertEquals("A", reordered[1].text)
        assertEquals("C", reordered[2].text)
        assertEquals(0, reordered[0].sortOrder)
        assertEquals(1, reordered[1].sortOrder)
        assertEquals(2, reordered[2].sortOrder)
    }

    @Test
    fun `color normalization falls back to yellow on unknown color names`() = runBlocking {
        val note = repository.create("Color test", "unknown_neon_color")
        assertEquals("yellow", note.colorPreset)

        val notePeach = repository.create("Peach test", "PEACH")
        assertEquals("peach", notePeach.colorPreset)
    }

    private class FakeNotebookStickyNoteDao : NotebookStickyNoteDao {
        private val storage = mutableMapOf<String, NotebookStickyNoteEntity>()
        private val flow = MutableStateFlow<List<NotebookStickyNoteEntity>>(emptyList())

        private fun emit() {
            flow.value = storage.values.sortedWith(compareBy({ it.sortOrder }, { it.createdAt }))
        }

        override fun observeAll(): Flow<List<NotebookStickyNoteEntity>> = flow

        override fun observeProminent(): Flow<List<NotebookStickyNoteEntity>> =
            flow.map { list -> list.filter { it.isProminent } }

        override suspend fun getAll(): List<NotebookStickyNoteEntity> =
            storage.values.sortedWith(compareBy({ it.sortOrder }, { it.createdAt }))

        override suspend fun getById(id: String): NotebookStickyNoteEntity? = storage[id]

        override suspend fun nextSortOrder(): Int =
            (storage.values.maxOfOrNull { it.sortOrder } ?: -1) + 1

        override suspend fun upsert(stickyNote: NotebookStickyNoteEntity) {
            storage[stickyNote.id] = stickyNote
            emit()
        }

        override suspend fun upsertAll(stickyNotes: List<NotebookStickyNoteEntity>) {
            stickyNotes.forEach { storage[it.id] = it }
            emit()
        }

        override suspend fun deleteById(id: String) {
            storage.remove(id)
            emit()
        }

        override suspend fun deleteAll() {
            storage.clear()
            emit()
        }
    }
}
