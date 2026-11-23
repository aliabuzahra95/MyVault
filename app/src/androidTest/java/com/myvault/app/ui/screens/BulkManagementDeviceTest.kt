package com.myvault.app.ui.screens

import android.graphics.Rect
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.myvault.app.MainActivity
import com.myvault.app.data.local.VaultDatabase
import com.myvault.app.data.local.entity.AttachmentEntity
import com.myvault.app.data.local.entity.FOLDER_MODE_LIBRARY
import com.myvault.app.data.local.entity.FOLDER_MODE_NOTEBOOK
import com.myvault.app.data.local.entity.FOLDER_MODE_PERSONAL
import com.myvault.app.data.local.entity.FOLDER_MODE_STUDY
import com.myvault.app.data.local.entity.FolderEntity
import com.myvault.app.data.local.entity.NOTEBOOK_ROOT_FOLDER_NAME
import com.myvault.app.data.local.entity.NoteEntity
import com.myvault.app.data.local.entity.NotebookStickyNoteEntity
import com.myvault.app.data.preferences.DrawerProfilePreferences
import com.myvault.app.data.preferences.VaultPreferences
import com.myvault.app.data.preferences.WORKSPACE_ISLAMIC_CORPUS
import com.myvault.app.data.preferences.WORKSPACE_PERSONAL
import com.myvault.app.data.repository.AttachmentRepository
import com.myvault.app.data.repository.BackupBinaryStore
import com.myvault.app.data.repository.BackupChangeJournal
import com.myvault.app.di.AppModule
import com.myvault.app.data.repository.NoteExportFormat
import com.myvault.app.data.repository.NoteExportRepository
import com.myvault.app.data.repository.NoteRepository
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BulkManagementDeviceTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val automation get() = instrumentation.uiAutomation
    private val testDatabase = lazy {
        Room.inMemoryDatabaseBuilder(context, VaultDatabase::class.java)
            .addCallback(VaultDatabase.BACKUP_JOURNAL_CALLBACK)
            .build()
    }
    private var uiDatabase: VaultDatabase? = null
    private val db get() = uiDatabase ?: testDatabase.value
    private val preferences get() = VaultPreferences(context)
    private val notes by lazy {
        NoteRepository(db, db.noteDao(), db.folderDao(), db.blockDao(), db.attachmentDao(),
            db.tagDao(), db.noteTableDao(), db.noteVersionDao(), db.pdfAnnotationDao(),
            db.pdfReadingProgressDao(), db.sourceBacklinkDao(), db.knowledgeTagDao())
    }
    private val exports by lazy {
        NoteExportRepository(context, db, db.noteDao(), db.noteTableDao(), db.blockDao(), db.attachmentDao())
    }
    private val attachments by lazy {
        val journal = BackupChangeJournal(db)
        AttachmentRepository(context, db, db.attachmentDao(), db.folderDao(), db.noteDao(),
            db.pdfAnnotationDao(), journal, BackupBinaryStore(context, db, journal))
    }

    @After fun closeFixtures() {
        if (testDatabase.isInitialized()) testDatabase.value.close()
        uiDatabase?.close()
    }

    @Test fun studyAndNotebookKeepTextFormattingAndWorkspaceIsolation() = runBlocking {
        val notebookRoot = folder(NOTEBOOK_ROOT_FOLDER_NAME, FOLDER_MODE_NOTEBOOK)
        val sticky = NotebookStickyNoteEntity(id(), "Disposable sticky", createdAt = 1, updatedAt = 1)
        db.notebookStickyNoteDao().upsert(sticky)
        val otherNote = note("Personal boundary", folder("Personal boundary", FOLDER_MODE_PERSONAL))
        for (mode in listOf(FOLDER_MODE_STUDY, FOLDER_MODE_NOTEBOOK)) {
            val root = if (mode == FOLDER_MODE_NOTEBOOK) notebookRoot else null
            val from = folder("Source $mode", mode, root)
            val to = folder("Destination $mode", mode, root)
            val first = note("Same / title", from, pinned = true)
            val second = note("Same / title", from)
            val keep = note("Unselected $mode", from)
            val longText = "Heading Alpha\n\n" + (1..150).joinToString("\n") {
                "Line $it  العربية والإنجليزية mixed English • item."
            } + "\n\nFinal marker Ω"
            val shortText = "First paragraph عربي\n\n• List item\nSecond paragraph"
            val marks = listOf(
                VaultStyleMark(0, 13, VaultInlineStyle.Heading),
                VaultStyleMark(15, 21, VaultInlineStyle.Bold),
                VaultStyleMark(22, 28, VaultInlineStyle.Italic),
                VaultStyleMark(22, 28, VaultInlineStyle.Underline),
                VaultStyleMark(29, 38, VaultInlineStyle.ColorBlue),
            ).toJsonArrayString()
            notes.saveRichText(first.id, longText, marks)
            notes.saveRichText(second.id, shortText, "[]")
            val ids = listOf(first.id, second.id)
            val before = ids.associateWith { db.blockDao().getForNote(it) }

            val txt = exports.stageSelectedNotes(ids, mode, NoteExportFormat.Text)
            try {
                ZipFile(txt.file).use { zip ->
                    assertEquals(2, zip.size())
                    val names = zip.entries().toList().map { it.name }
                    assertEquals(listOf("Same _ title.txt", "Same _ title (2).txt"), names)
                    assertArrayEquals(
                        "Same / title\n\n$longText".toByteArray(Charsets.UTF_8),
                        zip.getInputStream(zip.getEntry(names[0])).readBytes(),
                    )
                    assertEquals("Same / title\n\n$shortText", zip.getInputStream(zip.getEntry(names[1])).reader().readText())
                }
            } finally {
                txt.file.delete()
            }

            val pdf = exports.stageSelectedNotes(ids, mode, NoteExportFormat.Pdf)
            try {
                ZipFile(pdf.file).use { zip ->
                    assertEquals(2, zip.size())
                    val firstPdf = zip.getInputStream(zip.getEntry("Same _ title.pdf")).readBytes()
                    PDDocument.load(firstPdf).use { document ->
                        assertTrue(document.numberOfPages >= 3)
                        val text = PDFTextStripper().getText(document)
                        assertTrue(text.contains("Heading Alpha"))
                        assertTrue(text.contains("Final marker"))
                        assertTrue(text.contains(Regex("[\\u0600-\\u06ff]")))
                        (1..150).forEach { assertTrue("Missing line $it", text.contains(Regex("Line $it\\b"))) }
                    }
                    val sample = File(context.getExternalFilesDir(null), "Bulk-$mode-sample.pdf")
                    sample.writeBytes(firstPdf)
                }
            } finally {
                pdf.file.delete()
            }

            expectFailure { notes.moveSelectedNotes(ids + otherNote.id, mode, to) }
            assertEquals(from, db.noteDao().getById(first.id)?.folderId)
            notes.moveSelectedNotes(ids, mode, to)
            for (id in ids) {
                assertEquals(to, db.noteDao().getById(id)?.folderId)
                assertEquals(before[id], db.blockDao().getForNote(id))
            }
            assertTrue(db.noteDao().getById(first.id)!!.isPinned)
            assertEquals(keep, db.noteDao().getById(keep.id))
            val child = note("Unselected child $mode", to, parent = first.id)
            expectFailure { notes.deleteSelectedNotes(ids, mode) }
            assertNotNull(db.noteDao().getById(second.id))
            notes.deleteSelectedNotes(ids + child.id, mode)
            assertTrue(db.noteDao().getAllIncludingDeleted().filter { it.id in ids + child.id }.all { it.deletedAt != null })
            assertEquals(keep, db.noteDao().getById(keep.id))
        }
        assertEquals(sticky, db.notebookStickyNoteDao().getAll().first { it.id == sticky.id })
        assertEquals(otherNote, db.noteDao().getById(otherNote.id))
    }

    @Test fun mixedLibraryArchiveCopiesOriginalBytesAndRejectsMissingOrForeignFiles() = runBlocking {
        val to = folder("Library destination", FOLDER_MODE_LIBRARY)
        val otherFolder = folder("Other workspace", FOLDER_MODE_PERSONAL)
        val sourceNote = note("PDF source", null)
        val pdf = exports.stageSelectedNotes(listOf(sourceNote.id), FOLDER_MODE_STUDY, NoteExportFormat.Pdf)
        val docx = File.createTempFile("bulk-fixture", ".docx", context.cacheDir)
        ZipOutputStream(docx.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("word/document.xml"))
            out.write("<document>Arabic عربي and English</document>".toByteArray())
            out.closeEntry()
        }
        val text = File.createTempFile("bulk-fixture", ".txt", context.cacheDir).apply { writeText("Library text العربية") }
        try {
            val originals = linkedMapOf("Original.pdf" to pdf.file, "Original.docx" to docx, "Original.txt" to text)
            val entities = originals.map { (name, source) ->
                attachment(name, source, null)
            }
            val unselected = attachment("Keep.txt", text, null)
            val foreign = attachment("Foreign.txt", text, otherFolder)
            val missing = attachment("Missing.txt", File(text.parentFile, id()), null)
            val ids = entities.map { it.id }

            expectFailure { attachments.stageSelectedFiles(ids + missing.id, FOLDER_MODE_LIBRARY) }
            expectFailure { attachments.moveSelectedFiles(ids, FOLDER_MODE_LIBRARY, otherFolder) }
            expectFailure { attachments.deleteSelectedFiles(ids + foreign.id, FOLDER_MODE_LIBRARY) }
            assertEquals(entities, ids.map { db.attachmentDao().getByIdIncludingDeleted(it) })

            val zip = attachments.stageSelectedFiles(ids, FOLDER_MODE_LIBRARY)
            try {
                ZipFile(zip.file).use { archive ->
                    assertEquals(originals.keys, archive.entries().toList().map { it.name }.toSet())
                    originals.forEach { (name, file) ->
                        assertArrayEquals(file.readBytes(), archive.getInputStream(archive.getEntry(name)).readBytes())
                    }
                }
            } finally {
                zip.file.delete()
            }

            attachments.moveSelectedFiles(ids, FOLDER_MODE_LIBRARY, to)
            entities.forEach { original ->
                val moved = db.attachmentDao().getByIdIncludingDeleted(original.id)!!
                assertEquals(to, moved.libraryFolderId)
                assertEquals(original, moved.copy(libraryFolderId = null, orderIndex = original.orderIndex))
                assertArrayEquals(originals.getValue(original.fileName).readBytes(), File(moved.localPath).readBytes())
            }
            attachments.deleteSelectedFiles(ids, FOLDER_MODE_LIBRARY)
            assertTrue(ids.all { db.attachmentDao().getByIdIncludingDeleted(it)?.deletedAt != null })
            assertEquals(unselected, db.attachmentDao().getByIdIncludingDeleted(unselected.id))
            assertEquals(foreign, db.attachmentDao().getByIdIncludingDeleted(foreign.id))
        } finally {
            listOf(pdf.file, docx, text).forEach(File::delete)
        }
    }

    @Test fun actualStudyNotebookAndLibraryControlsSaveMoveCancelAndDelete() {
        uiDatabase = AppModule.provideDatabase(context)
        val run = UUID.randomUUID().toString().take(7)
        val files = mutableListOf<File>()
        val scenarios = runBlocking {
            preferences.setWorkspace(WORKSPACE_ISLAMIC_CORPUS)
            val notebookRoot = db.folderDao().getAll().firstOrNull { it.name == NOTEBOOK_ROOT_FOLDER_NAME }?.id
                ?: folder(NOTEBOOK_ROOT_FOLDER_NAME, FOLDER_MODE_NOTEBOOK)
            listOf("Study" to FOLDER_MODE_STUDY, "Muslim Notebook" to FOLDER_MODE_NOTEBOOK, "Library" to FOLDER_MODE_LIBRARY).map { (screen, mode) ->
                val parent = notebookRoot.takeIf { mode == FOLDER_MODE_NOTEBOOK }
                val to = folder("Batch destination $run $screen", mode, parent)
                val names = listOf("$screen batch A $run", "$screen batch B $run", "$screen keep $run")
                    .map { if (mode == FOLDER_MODE_LIBRARY) "$it.txt" else it }
                val ids = names.map { name ->
                    if (mode == FOLDER_MODE_LIBRARY) {
                        val source = File.createTempFile("bulk-ui-fixture", ".txt", context.filesDir)
                            .apply { writeText("Original العربية for $name") }
                        files += source
                        attachment(name, source, null).id
                    } else {
                        note(name, parent).id
                    }
                }
                UiFixture(screen, mode, to, "Batch destination $run $screen", names, ids)
            }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                for (fixture in scenarios) {
                    openDrawer()
                    tap(text(fixture.screen))
                    fun select() {
                        val first = bounds(text(fixture.names[0]))
                        shell("input swipe ${first.centerX()} ${first.centerY()} ${first.centerX()} ${first.centerY()} 650")
                        tap(text("Select multiple"))
                        tap(text(fixture.names[1]))
                        text("2 selected")
                    }
                    select()
                    tap(text("Export"))
                    if (fixture.mode != FOLDER_MODE_LIBRARY) {
                        text("TXT"); text("PDF"); tap(text("Save"))
                    }
                    saveWithAndroidPicker()
                    reliablyWaitForNoSelection()
                    if (fixture.mode != FOLDER_MODE_LIBRARY) {
                        select()
                        tap(text("Export")); tap(text("PDF")); tap(text("Save")); saveWithAndroidPicker()
                        reliablyWaitForNoSelection()
                    }
                    select()
                    tap(text("Move")); text("Move 2 " + if (fixture.mode == FOLDER_MODE_LIBRARY) "files" else "notes")
                    tap(text(fixture.destinationName))
                    eventually { fixture.ids.take(2).all { id -> runBlocking { folderOf(fixture, id) } == fixture.destination } }

                    tap(text(fixture.destinationName))
                    select()
                    val prompt = "Delete 2 " + if (fixture.mode == FOLDER_MODE_LIBRARY) "files?" else "notes?"
                    tap(text("Delete")); text(prompt); tap(text("Cancel"))
                    text(fixture.names[0]); text(fixture.names[1])
                    assertTrue(fixture.ids.none { runBlocking { isDeleted(fixture, it) } })
                    tap(text("Delete")); text(prompt); tap(text("Delete"))
                    eventually { fixture.ids.take(2).all { runBlocking { isDeleted(fixture, it) } } }
                    assertFalse(runBlocking { isDeleted(fixture, fixture.ids.last()) })
                }
            }
        } finally {
            runBlocking {
                for (fixture in scenarios) {
                    if (fixture.mode == FOLDER_MODE_LIBRARY) db.attachmentDao().deleteByIds(fixture.ids)
                    else db.noteDao().deleteByIds(fixture.ids)
                    db.folderDao().deleteByIds(listOf(fixture.destination))
                }
            }
            files.forEach(File::delete)
        }
    }

    private data class UiFixture(
        val screen: String,
        val mode: String,
        val destination: String,
        val destinationName: String,
        val names: List<String>,
        val ids: List<String>,
    )

    private suspend fun folderOf(fixture: UiFixture, id: String): String? =
        if (fixture.mode == FOLDER_MODE_LIBRARY) db.attachmentDao().getByIdIncludingDeleted(id)?.libraryFolderId
        else db.noteDao().getById(id)?.folderId

    private suspend fun isDeleted(fixture: UiFixture, id: String): Boolean =
        if (fixture.mode == FOLDER_MODE_LIBRARY) db.attachmentDao().getByIdIncludingDeleted(id)?.deletedAt != null
        else db.noteDao().getAllIncludingDeleted().any { it.id == id && it.deletedAt != null }

    private fun saveWithAndroidPicker() {
        tap(find { it.packageName?.toString()?.endsWith("documentsui") == true && it.text?.toString() == "Save" })
    }

    private fun reliablyWaitForNoSelection() {
        find { it.packageName?.toString() == "com.myvault.app" }
        eventually { nodes().none { it.text?.toString() in setOf("2 selected", "Working…") } }
    }

    @Test fun actualDrawerTogglesFromAvatarNameAndLabelAndPersistsWorkspace() {
        runBlocking {
            preferences.setWorkspace(WORKSPACE_PERSONAL)
            DrawerProfilePreferences(context).setName("local", "Ali AH")
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            openDrawer()
            val header = bounds(text("Ali AH"))
            tapAt(header.left - 42, header.centerY() + 10)
            verifyWorkspace(WORKSPACE_ISLAMIC_CORPUS, "ISLAMIC CORPUS")
            tap(text("Ali AH"))
            verifyWorkspace(WORKSPACE_PERSONAL, "PERSONAL")
            tap(text("PERSONAL"))
            verifyWorkspace(WORKSPACE_ISLAMIC_CORPUS, "ISLAMIC CORPUS")
            repeat(2) {
                tap(text("ISLAMIC CORPUS"))
                verifyWorkspace(WORKSPACE_PERSONAL, "PERSONAL")
                tap(text("Ali AH"))
                verifyWorkspace(WORKSPACE_ISLAMIC_CORPUS, "ISLAMIC CORPUS")
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            openDrawer()
            text("ISLAMIC CORPUS")
            text("Ali AH")
            assertNoOldDialogs()
        }
    }

    private fun verifyWorkspace(workspace: String, label: String) {
        eventually {
            runBlocking { preferences.userPreferences.first().workspace } == workspace
        }
        assertNoOldDialogs()
        openDrawer()
        text(label)
        text("Ali AH")
    }

    private fun assertNoOldDialogs() {
        assertFalse(nodes().any { it.text?.toString() in setOf("Switch workspace", "Display name") })
    }

    private fun openDrawer() {
        tap(find { it.contentDescription?.toString() == "Open navigation" })
    }

    private fun text(value: String) = find { it.text?.toString() == value }

    private fun find(predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        repeat(120) {
            nodes().firstOrNull(predicate)?.let { return it }
            SystemClock.sleep(75)
        }
        error("Missing UI element. Visible controls: " + nodes().mapNotNull { it.text ?: it.contentDescription })
    }

    private fun nodes(): List<AccessibilityNodeInfo> {
        if (Build.VERSION.SDK_INT >= 33) automation.clearCache()
        fun walk(node: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> =
            if (node == null) emptyList() else listOf(node) + (0 until node.childCount).flatMap { walk(node.getChild(it)) }
        return walk(automation.rootInActiveWindow).filter { it.isVisibleToUser }
    }

    private fun tap(node: AccessibilityNodeInfo) = bounds(node).let { tapAt(it.centerX(), it.centerY()) }

    private fun tapAt(x: Int, y: Int) {
        shell("input tap $x $y")
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes() }
        SystemClock.sleep(450)
    }

    private fun bounds(node: AccessibilityNodeInfo) = Rect().also(node::getBoundsInScreen)

    private fun eventually(predicate: () -> Boolean) {
        repeat(100) {
            if (predicate()) return
            SystemClock.sleep(60)
        }
        error("Expected state change did not occur")
    }

    private suspend fun expectFailure(operation: suspend () -> Unit) {
        try {
            operation()
            fail("Expected a rejected operation")
        } catch (_: IllegalStateException) {
            // Workspace and file validation must reject the entire request.
        }
    }

    private fun id() = UUID.randomUUID().toString()

    private suspend fun folder(name: String, mode: String, parent: String? = null): String =
        id().also { db.folderDao().upsertAll(listOf(FolderEntity(it, parent, name, orderIndex = 0, isFavourite = false,
            mode = mode, createdAt = 1, updatedAt = 1))) }

    private suspend fun note(title: String, folder: String?, pinned: Boolean = false, parent: String? = null): NoteEntity =
        NoteEntity(id(), folder, parent, title, "Fixture body", pinned, isFavourite = false, createdAt = 1, updatedAt = 1).also {
            db.noteDao().upsertAll(listOf(it))
        }

    private suspend fun attachment(name: String, file: File, folder: String?): AttachmentEntity =
        AttachmentEntity(id(), "", folder, name, when (name.substringAfterLast('.')) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            else -> "text/plain"
        }, file.length(), file.absolutePath, null, createdAt = 1).also {
            db.attachmentDao().upsertAll(listOf(it))
        }
}
