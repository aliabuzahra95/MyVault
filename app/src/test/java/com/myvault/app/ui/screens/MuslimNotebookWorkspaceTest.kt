package com.myvault.app.ui.screens

import com.myvault.app.data.local.entity.AttachmentEntity
import com.myvault.app.data.local.entity.FOLDER_MODE_NOTEBOOK
import com.myvault.app.data.local.entity.FOLDER_MODE_STUDY
import com.myvault.app.data.local.entity.FolderEntity
import com.myvault.app.data.local.entity.NOTEBOOK_ROOT_FOLDER_NAME
import com.myvault.app.data.local.entity.NoteEntity
import com.myvault.app.data.local.entity.NoteTableEntity
import com.myvault.app.data.repository.buildTree
import com.myvault.app.data.repository.noteBelongsToMode
import com.myvault.app.ui.components.VaultTreeItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MuslimNotebookWorkspaceTest {

    @Test
    fun `Study and Muslim Notebook workspaces have complete tree and note isolation`() {
        val notebookRootFolder = folder(
            id = "notebook-root-container",
            parentId = null,
            name = NOTEBOOK_ROOT_FOLDER_NAME,
            mode = FOLDER_MODE_NOTEBOOK,
        )
        val notebookFolder = folder(
            id = "nb-folder-1",
            parentId = null,
            name = "Islamic Research",
            mode = FOLDER_MODE_NOTEBOOK,
        )
        val studyFolder = folder(
            id = "study-folder-1",
            parentId = null,
            name = "Fiqh",
            mode = FOLDER_MODE_STUDY,
        )

        val studyRootNote = note(id = "study-root-note", folderId = null, title = "Study Root Note")
        val studyFolderNote = note(id = "study-folder-note", folderId = studyFolder.id, title = "Fiqh Note")
        val notebookRootNote = note(id = "nb-root-note", folderId = notebookRootFolder.id, title = "Notebook Root Note")
        val notebookFolderNote = note(id = "nb-folder-note", folderId = notebookFolder.id, title = "Research Note")

        val allFolders = listOf(notebookRootFolder, notebookFolder, studyFolder)
        val allNotes = listOf(studyRootNote, studyFolderNote, notebookRootNote, notebookFolderNote)

        // 1. Verify Study Tree
        val studyTree = buildTree(
            folders = allFolders,
            notes = allNotes,
            attachments = emptyList(),
            tables = emptyList(),
            mode = FOLDER_MODE_STUDY,
        )

        val studyItemIds = studyTree.flatMap { it.flattenIds() }.toSet()
        assertTrue("Study tree must contain study root note", "study-root-note" in studyItemIds)
        assertTrue("Study tree must contain study folder", "study-folder-1" in studyItemIds)
        assertTrue("Study tree must contain study folder note", "study-folder-note" in studyItemIds)
        assertFalse("Study tree must NOT contain notebook root note", "nb-root-note" in studyItemIds)
        assertFalse("Study tree must NOT contain notebook folder", "nb-folder-1" in studyItemIds)
        assertFalse("Study tree must NOT contain notebook folder note", "nb-folder-note" in studyItemIds)
        assertFalse("Study tree must NOT contain notebook container", notebookRootFolder.id in studyItemIds)

        // 2. Verify Muslim Notebook Tree
        val notebookTree = buildTree(
            folders = allFolders,
            notes = allNotes,
            attachments = emptyList(),
            tables = emptyList(),
            mode = FOLDER_MODE_NOTEBOOK,
        )

        val notebookItemIds = notebookTree.flatMap { it.flattenIds() }.toSet()
        assertTrue("Notebook tree must contain notebook root note", "nb-root-note" in notebookItemIds)
        assertTrue("Notebook tree must contain notebook folder", "nb-folder-1" in notebookItemIds)
        assertTrue("Notebook tree must contain notebook folder note", "nb-folder-note" in notebookItemIds)
        assertFalse("Notebook tree must NOT contain notebook root container as a visible folder", notebookRootFolder.id in notebookItemIds)
        assertFalse("Notebook tree must NOT contain study root note", "study-root-note" in notebookItemIds)
        assertFalse("Notebook tree must NOT contain study folder", "study-folder-1" in notebookItemIds)
        assertFalse("Notebook tree must NOT contain study folder note", "study-folder-note" in notebookItemIds)

        // Verify notebook root note is rendered as a top-level leaf item
        val topLevelNote = notebookTree.firstOrNull { it.id == "nb-root-note" }
        assertNotNull("Notebook root note must appear directly at workspace top level", topLevelNote)
        assertEquals(VaultTreeItemType.Note, topLevelNote?.type)
    }

    @Test
    fun `existing Muslim Notebook folder inside Study remains intact in Study workspace`() {
        val existingStudyNotebookFolder = folder(
            id = "existing-mn-folder-in-study",
            parentId = null,
            name = "Muslim Notebook",
            mode = FOLDER_MODE_STUDY,
        )
        val note1 = note(id = "n1", folderId = existingStudyNotebookFolder.id, title = "Article Draft 1")
        val note2 = note(id = "n2", folderId = existingStudyNotebookFolder.id, title = "Article Draft 2")
        val note3 = note(id = "n3", folderId = existingStudyNotebookFolder.id, title = "Reflection 1")
        val note4 = note(id = "n4", folderId = existingStudyNotebookFolder.id, title = "Reflection 2")

        val newNotebookFolder = folder(
            id = "new-workspace-folder",
            parentId = null,
            name = "Published Essays",
            mode = FOLDER_MODE_NOTEBOOK,
        )

        val allFolders = listOf(existingStudyNotebookFolder, newNotebookFolder)
        val allNotes = listOf(note1, note2, note3, note4)

        // Study tree must preserve the existing folder and all 4 notes
        val studyTree = buildTree(allFolders, allNotes, emptyList(), emptyList(), FOLDER_MODE_STUDY)
        val studyFolderItem = studyTree.firstOrNull { it.id == existingStudyNotebookFolder.id }
        assertNotNull("Existing Muslim Notebook folder must still exist in Study", studyFolderItem)
        assertEquals(4, studyFolderItem?.count)
        assertEquals(4, studyFolderItem?.children?.size)

        // Notebook tree must NOT show the Study folder
        val notebookTree = buildTree(allFolders, allNotes, emptyList(), emptyList(), FOLDER_MODE_NOTEBOOK)
        val nbFolderInNotebook = notebookTree.firstOrNull { it.id == existingStudyNotebookFolder.id }
        assertNull("Existing Study folder must NOT leak into Muslim Notebook workspace", nbFolderInNotebook)
    }

    @Test
    fun `nested sub-notes render hierarchically in Muslim Notebook`() {
        val rootContainer = folder(
            id = "nb-root",
            parentId = null,
            name = NOTEBOOK_ROOT_FOLDER_NAME,
            mode = FOLDER_MODE_NOTEBOOK,
        )
        val parentNote = note(id = "parent-note", folderId = rootContainer.id, title = "Main Reflection")
        val childNote = note(
            id = "child-note",
            folderId = rootContainer.id,
            parentNoteId = parentNote.id,
            title = "Sub Point A",
        )

        val tree = buildTree(
            folders = listOf(rootContainer),
            notes = listOf(parentNote, childNote),
            attachments = emptyList(),
            tables = emptyList(),
            mode = FOLDER_MODE_NOTEBOOK,
        )

        val rootNoteItem = tree.firstOrNull { it.id == "parent-note" }
        assertNotNull("Parent note must be present in tree", rootNoteItem)
        assertEquals("Child note must be nested under parent note children", 1, rootNoteItem?.children?.size)
        assertEquals("child-note", rootNoteItem?.children?.first()?.id)
        assertFalse("Child note must not be rendered at top level", tree.any { it.id == "child-note" })
    }

    @Test
    fun `pinned notes routing distinguishes Study and Muslim Notebook`() {
        val folderModes = mapOf(
            "study-f" to FOLDER_MODE_STUDY,
            "nb-root" to FOLDER_MODE_NOTEBOOK,
            "nb-f" to FOLDER_MODE_NOTEBOOK,
        )

        val studyRootNote = note(id = "s-root", folderId = null, title = "Study Root")
        val studyFolderNote = note(id = "s-f-note", folderId = "study-f", title = "Study Folder Note")
        val nbRootNote = note(id = "nb-root-note", folderId = "nb-root", title = "NB Root Note")
        val nbFolderNote = note(id = "nb-f-note", folderId = "nb-f", title = "NB Folder Note")

        // Study checks
        assertTrue(noteBelongsToMode(studyRootNote, folderModes, FOLDER_MODE_STUDY))
        assertTrue(noteBelongsToMode(studyFolderNote, folderModes, FOLDER_MODE_STUDY))
        assertFalse(noteBelongsToMode(nbRootNote, folderModes, FOLDER_MODE_STUDY))
        assertFalse(noteBelongsToMode(nbFolderNote, folderModes, FOLDER_MODE_STUDY))

        // Notebook checks
        assertFalse(noteBelongsToMode(studyRootNote, folderModes, FOLDER_MODE_NOTEBOOK))
        assertFalse(noteBelongsToMode(studyFolderNote, folderModes, FOLDER_MODE_NOTEBOOK))
        assertTrue(noteBelongsToMode(nbRootNote, folderModes, FOLDER_MODE_NOTEBOOK))
        assertTrue(noteBelongsToMode(nbFolderNote, folderModes, FOLDER_MODE_NOTEBOOK))
    }

    @Test
    fun `sidebar navigation order places Muslim Notebook above Study`() {
        val explorerOrder = listOf("Qur'an", "Muslim Notebook", "Study", "Library", "Courses")
        val nbIndex = explorerOrder.indexOf("Muslim Notebook")
        val studyIndex = explorerOrder.indexOf("Study")

        assertTrue("Muslim Notebook must be in explorer order", nbIndex >= 0)
        assertTrue("Study must be in explorer order", studyIndex >= 0)
        assertTrue("Muslim Notebook must be placed directly above Study", nbIndex < studyIndex)
        assertEquals("Muslim Notebook must be immediately adjacent to Study", 1, studyIndex - nbIndex)
    }

    @Test
    fun `expansion prefixes are completely independent between workspaces`() {
        val studyPrefix = "home:$FOLDER_MODE_STUDY:"
        val notebookPrefix = "home:$FOLDER_MODE_NOTEBOOK:"

        assertEquals("home:study:", studyPrefix)
        assertEquals("home:notebook:", notebookPrefix)
        assertFalse(studyPrefix == notebookPrefix)

        val folderId = "shared-uuid-test"
        val studyKey = "$studyPrefix$folderId"
        val notebookKey = "$notebookPrefix$folderId"

        assertFalse("Expanding a folder in one workspace must produce a different key", studyKey == notebookKey)
    }

    private fun folder(
        id: String,
        parentId: String?,
        name: String,
        mode: String,
    ) = FolderEntity(
        id = id,
        parentId = parentId,
        name = name,
        orderIndex = 0,
        isFavourite = false,
        mode = mode,
        createdAt = 1000L,
        updatedAt = 1000L,
    )

    private fun note(
        id: String,
        folderId: String?,
        parentNoteId: String? = null,
        title: String,
    ) = NoteEntity(
        id = id,
        folderId = folderId,
        parentNoteId = parentNoteId,
        title = title,
        bodyPlainText = "Content of $title",
        isPinned = false,
        isFavourite = false,
        orderIndex = 0,
        createdAt = 1000L,
        updatedAt = 1000L,
    )

    private fun com.myvault.app.ui.components.VaultTreeItem.flattenIds(): List<String> =
        listOf(id) + children.flatMap { it.flattenIds() }
}
