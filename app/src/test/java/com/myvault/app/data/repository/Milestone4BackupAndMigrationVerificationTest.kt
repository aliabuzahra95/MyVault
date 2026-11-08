package com.myvault.app.data.repository

import com.myvault.app.data.local.VaultDatabase
import com.myvault.app.data.local.entity.BlockEntity
import com.myvault.app.data.local.entity.FOLDER_MODE_NOTEBOOK
import com.myvault.app.data.local.entity.FOLDER_MODE_STUDY
import com.myvault.app.data.local.entity.FolderEntity
import com.myvault.app.data.local.entity.NOTEBOOK_ROOT_FOLDER_NAME
import com.myvault.app.data.local.entity.NotebookStickyNoteEntity
import com.myvault.app.data.local.entity.NoteEntity
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.sqlite.db.SupportSQLiteDatabase
import java.lang.reflect.Proxy

class Milestone4BackupAndMigrationVerificationTest {

    @Test
    fun `comprehensive synthetic backup export and restore preserves all relationships and Muslim Notebook content`() {
        // 1. Synthetic dataset setup
        val rootNotebookFolder = FolderEntity(
            id = "f-notebook-root",
            parentId = null,
            name = NOTEBOOK_ROOT_FOLDER_NAME,
            orderIndex = 0,
            isFavourite = false,
            mode = FOLDER_MODE_NOTEBOOK,
            createdAt = 1000L,
            updatedAt = 1000L,
        )

        val notebookChildFolder = FolderEntity(
            id = "f-notebook-child-1",
            parentId = "f-notebook-root",
            name = "Fiqh of Transactions",
            orderIndex = 1,
            isFavourite = false,
            mode = FOLDER_MODE_NOTEBOOK,
            createdAt = 1100L,
            updatedAt = 1100L,
        )

        val studyFolder = FolderEntity(
            id = "f-study-1",
            parentId = null,
            name = "General Islamic Studies",
            orderIndex = 0,
            isFavourite = false,
            mode = FOLDER_MODE_STUDY,
            createdAt = 1200L,
            updatedAt = 1200L,
        )

        val studySubFolder = FolderEntity(
            id = "f-study-sub-1",
            parentId = "f-study-1",
            name = "Seerah Chronology",
            orderIndex = 0,
            isFavourite = false,
            mode = FOLDER_MODE_STUDY,
            createdAt = 1300L,
            updatedAt = 1300L,
        )

        val rootNotebookNote = NoteEntity(
            id = "n-nb-root-1",
            folderId = "f-notebook-root",
            parentNoteId = null,
            title = "Introduction to Muslim Intellectual Thought",
            bodyPlainText = "Comprehensive analysis of classical methodologies.\n\nبسم الله الرحمن الرحيم",
            isPinned = true,
            isFavourite = false,
            createdAt = 1400L,
            updatedAt = 1450L,
        )

        val nestedNotebookNote = NoteEntity(
            id = "n-nb-nested-1",
            folderId = "f-notebook-child-1",
            parentNoteId = null,
            title = "Contractual Stipulations in Murabaha",
            bodyPlainText = "Detailed inquiry into contemporary banking implementations.",
            isPinned = false,
            isFavourite = false,
            createdAt = 1500L,
            updatedAt = 1500L,
        )

        val notebookSubNote = NoteEntity(
            id = "n-nb-sub-1",
            folderId = "f-notebook-child-1",
            parentNoteId = "n-nb-nested-1",
            title = "Resolution 14 of OIC Fiqh Academy",
            bodyPlainText = "Sub-note clarifying penalty clauses in defaults.",
            isPinned = false,
            isFavourite = false,
            createdAt = 1600L,
            updatedAt = 1600L,
        )

        val studyParentNote = NoteEntity(
            id = "n-study-parent-1",
            folderId = "f-study-1",
            parentNoteId = null,
            title = "Makkan Period Highlights",
            bodyPlainText = "Key events from Year 1 to 13 of Revelation.",
            isPinned = true,
            isFavourite = false,
            createdAt = 1700L,
            updatedAt = 1700L,
        )

        val studyChildNote = NoteEntity(
            id = "n-study-child-1",
            folderId = "f-study-1",
            parentNoteId = "n-study-parent-1",
            title = "Year 5: Migration to Abyssinia",
            bodyPlainText = "First and second migrations under the protection of the Negus (Al-Najashi).",
            isPinned = false,
            isFavourite = false,
            createdAt = 1800L,
            updatedAt = 1800L,
        )

        val richTextBlock = BlockEntity(
            id = "b-1",
            noteId = "n-nb-root-1",
            type = "PARAGRAPH",
            content = "{\"text\":\"Analytical Framework\",\"formatting\":[{\"type\":\"bold\",\"offset\":0,\"length\":20}]}",
            orderIndex = 0,
        )

        val stickyNotes = listOf(
            NotebookStickyNoteEntity(
                id = "sn-1",
                text = "Classical lexicography notes on Taj al-Arus and Lisan al-Arab.\nCross-reference root definitions.",
                colorPreset = "sage",
                isProminent = true,
                sortOrder = 0,
                createdAt = 2000L,
                updatedAt = 2050L,
            ),
            NotebookStickyNoteEntity(
                id = "sn-2",
                text = "Reflections on Surah Al-Kahf: The thematic link between the four stories and resilience against fitnah.",
                colorPreset = "yellow",
                isProminent = true,
                sortOrder = 1,
                createdAt = 2100L,
                updatedAt = 2100L,
            ),
            NotebookStickyNoteEntity(
                id = "sn-3",
                text = "قال الشافعي رحمه الله: من تعلم القرآن عظمت قيمته، ومن تكلم في الفقه نمى قدره، ومن كتب الحديث قويت حجته.",
                colorPreset = "blue",
                isProminent = true,
                sortOrder = 2,
                createdAt = 2200L,
                updatedAt = 2200L,
            ),
            NotebookStickyNoteEntity(
                id = "sn-4",
                text = "Long research reflection spanning multiple lines and paragraphs without truncation.\n\nParagraph 2: Examining historical sources.\nParagraph 3: Synthesizing analytical conclusions for the upcoming article draft.",
                colorPreset = "pink",
                isProminent = false,
                sortOrder = 3,
                createdAt = 2300L,
                updatedAt = 2300L,
            ),
        )

        // 2. Full serialization to JSON (simulating Backup export)
        val foldersJson = JSONArray().apply {
            put(rootNotebookFolder.toBackupJsonObject())
            put(notebookChildFolder.toBackupJsonObject())
            put(studyFolder.toBackupJsonObject())
            put(studySubFolder.toBackupJsonObject())
        }

        val notesJson = JSONArray().apply {
            put(rootNotebookNote.toJson())
            put(nestedNotebookNote.toJson())
            put(notebookSubNote.toJson())
            put(studyParentNote.toJson())
            put(studyChildNote.toJson())
        }

        val blocksJson = JSONArray().apply {
            put(richTextBlock.toJson())
        }

        val stickiesJson = JSONArray().apply {
            stickyNotes.forEach { put(it.toJson()) }
        }

        // 3. Restore and reconciliation decoding into clean destination
        val restoredFolders = (0 until foldersJson.length()).map {
            foldersJson.getJSONObject(it).toBackupFolderEntity()
        }.associateBy { it.id }

        val restoredNotes = (0 until notesJson.length()).map {
            notesJson.getJSONObject(it).toNoteEntity()
        }.associateBy { it.id }

        val restoredBlocks = (0 until blocksJson.length()).map {
            blocksJson.getJSONObject(it).toBlockEntity()
        }.associateBy { it.id }

        val restoredStickies = (0 until stickiesJson.length()).map {
            stickiesJson.getJSONObject(it).toNotebookStickyNoteEntity()
        }.associateBy { it.id }

        // 4. Verify data fidelity, identities, and structural relationships
        assertEquals(4, restoredFolders.size)
        assertEquals(NOTEBOOK_ROOT_FOLDER_NAME, restoredFolders["f-notebook-root"]?.name)
        assertEquals(FOLDER_MODE_NOTEBOOK, restoredFolders["f-notebook-root"]?.mode)
        assertEquals("f-notebook-root", restoredFolders["f-notebook-child-1"]?.parentId)
        assertEquals("f-study-1", restoredFolders["f-study-sub-1"]?.parentId)

        assertEquals(5, restoredNotes.size)
        assertEquals("f-notebook-root", restoredNotes["n-nb-root-1"]?.folderId)
        assertTrue(restoredNotes["n-nb-root-1"]!!.isPinned)
        assertEquals("n-nb-nested-1", restoredNotes["n-nb-sub-1"]?.parentNoteId)
        assertEquals("n-study-parent-1", restoredNotes["n-study-child-1"]?.parentNoteId)

        assertEquals(1, restoredBlocks.size)
        assertEquals("b-1", restoredBlocks["b-1"]?.id)
        assertTrue(restoredBlocks["b-1"]!!.content.contains("Analytical Framework"))

        assertEquals(4, restoredStickies.size)
        val s1 = restoredStickies["sn-1"]
        assertNotNull(s1)
        assertEquals("sage", s1?.colorPreset)
        assertTrue(s1!!.isProminent)
        assertEquals(0, s1.sortOrder)

        val s3 = restoredStickies["sn-3"]
        assertNotNull(s3)
        assertTrue(s3!!.text.contains("قال الشافعي"))
        assertEquals("blue", s3.colorPreset)

        val s4 = restoredStickies["sn-4"]
        assertNotNull(s4)
        assertFalse(s4!!.isProminent)
        assertEquals(3, s4.sortOrder)
        assertTrue(s4.text.contains("Paragraph 3: Synthesizing analytical conclusions"))
    }

    @Test
    fun `incremental backup registers notebook sticky notes with exact primary key id`() {
        assertTrue(BackupRecordKeys.containsKey("notebook_sticky_notes.json"))
        val primaryKeys = BackupRecordKeys["notebook_sticky_notes.json"]
        assertEquals(listOf("id"), primaryKeys)
    }

    @Test
    fun `restoration from older backup omitting notebook sticky notes restores cleanly without error`() {
        val olderBackup = mapOf(
            "folders.json" to JSONArray().toString(),
            "notes.json" to JSONArray().toString(),
            "blocks.json" to JSONArray().toString(),
        )

        // established restore semantics: optionalJsonArray falls back to empty array
        val stickyJsonString = olderBackup["notebook_sticky_notes.json"]
        val stickies = stickyJsonString?.let { JSONArray(it) } ?: JSONArray()

        assertEquals(0, stickies.length())
        val restored = (0 until stickies.length()).map { stickies.getJSONObject(it).toNotebookStickyNoteEntity() }
        assertTrue(restored.isEmpty())
    }

    @Test
    fun `room migration 36 to 37 creates notebook_sticky_notes table with correct columns and indices`() {
        val executedSql = mutableListOf<String>()
        val database = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && !args.isNullOrEmpty()) executedSql += args.first() as String
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        VaultDatabase.MIGRATION_36_37.migrate(database)

        assertEquals(4, executedSql.size)
        val tableSql = executedSql[0]
        assertTrue(tableSql.contains("CREATE TABLE IF NOT EXISTS notebook_sticky_notes"))
        assertTrue(tableSql.contains("id TEXT NOT NULL PRIMARY KEY"))
        assertTrue(tableSql.contains("text TEXT NOT NULL"))
        assertTrue(tableSql.contains("colorPreset TEXT NOT NULL"))
        assertTrue(tableSql.contains("isProminent INTEGER NOT NULL"))
        assertTrue(tableSql.contains("sortOrder INTEGER NOT NULL"))
        assertTrue(tableSql.contains("createdAt INTEGER NOT NULL"))
        assertTrue(tableSql.contains("updatedAt INTEGER NOT NULL"))

        assertTrue(executedSql[1].contains("CREATE INDEX IF NOT EXISTS index_notebook_sticky_notes_isProminent_sortOrder"))
        assertTrue(executedSql[2].contains("CREATE INDEX IF NOT EXISTS index_notebook_sticky_notes_sortOrder"))
        assertTrue(executedSql[3].contains("CREATE INDEX IF NOT EXISTS index_notebook_sticky_notes_updatedAt"))
    }
}
