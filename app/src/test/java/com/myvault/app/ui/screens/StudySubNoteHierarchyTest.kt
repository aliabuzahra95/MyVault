package com.myvault.app.ui.screens

import com.myvault.app.data.local.entity.FOLDER_MODE_STUDY
import com.myvault.app.data.local.entity.FolderEntity
import com.myvault.app.data.local.entity.NoteEntity
import com.myvault.app.data.repository.buildTree
import com.myvault.app.ui.components.VaultMobileWebExplorerNodeType
import com.myvault.app.ui.components.VaultTreeItem
import com.myvault.app.ui.components.VaultTreeItemType
import com.myvault.app.ui.model.StudySortMode
import com.myvault.app.ui.model.moveStudySibling
import com.myvault.app.ui.model.studySorted
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudySubNoteHierarchyTest {

    private val projectRoot: Path = generateSequence(Paths.get(System.getProperty("user.dir")).toAbsolutePath()) { it.parent }
        .first { Files.exists(it.resolve("app/src/main/java/com/myvault/app/ui/screens/HomeScreen.kt")) }

    private fun source(relative: String): String =
        String(Files.readAllBytes(projectRoot.resolve("app/src/main/java/com/myvault/app/$relative")))

    private fun folder(id: String, name: String, order: Int = 0) = FolderEntity(
        id = id,
        parentId = null,
        name = name,
        orderIndex = order,
        isFavourite = false,
        mode = FOLDER_MODE_STUDY,
        createdAt = 1000L,
        updatedAt = 1000L,
    )

    private fun note(
        id: String,
        title: String,
        folderId: String,
        parentNoteId: String? = null,
        order: Int = 0,
        updated: Long = 1000L,
    ) = NoteEntity(
        id = id,
        folderId = folderId,
        parentNoteId = parentNoteId,
        title = title,
        bodyPlainText = "Body text for $title",
        isPinned = false,
        isFolderPinned = false,
        isFavourite = false,
        orderIndex = order,
        createdAt = 1000L,
        updatedAt = updated,
    )

    @Test
    fun `folder count accounts for all notes including sub-notes in both sidebar and tree`() {
        // Synthetic representation of user's 4-note hierarchy:
        // 2 parent notes, each with a child sub-note
        val folder = folder("mn_folder", "Muslim Notebook")
        val notes = listOf(
            note("p1", "Parent 1", folderId = "mn_folder", parentNoteId = null, order = 0),
            note("c1", "Child 1", folderId = "mn_folder", parentNoteId = "p1", order = 0),
            note("p2", "Parent 2", folderId = "mn_folder", parentNoteId = null, order = 1),
            note("c2", "Child 2", folderId = "mn_folder", parentNoteId = "p2", order = 0),
        )

        val tree = buildTree(listOf(folder), notes, emptyList(), emptyList(), FOLDER_MODE_STUDY)
        val folderItem = tree.first { it.id == "mn_folder" }

        // 1. The folder count reflects all 4 notes
        assertEquals(4, folderItem.count)

        // 2. Direct folder children contain the 2 parent notes
        assertEquals(listOf("p1", "p2"), folderItem.children.map { it.id })

        // 3. Child notes appear strictly beneath their respective parents
        val p1Item = folderItem.children.first { it.id == "p1" }
        val p2Item = folderItem.children.first { it.id == "p2" }
        assertEquals(listOf("c1"), p1Item.children.map { it.id })
        assertEquals(listOf("c2"), p2Item.children.map { it.id })

        // 4. No note appears more than once anywhere in the hierarchy
        val allNodeIds = collectAllIds(tree)
        assertEquals(allNodeIds.size, allNodeIds.distinct().size)
    }

    @Test
    fun `visibleStudyRows accounts for parent notes and child notes with correct indentation depth`() {
        val folder = folder("mn_folder", "Muslim Notebook")
        val notes = listOf(
            note("p1", "Parent 1", folderId = "mn_folder", parentNoteId = null, order = 0),
            note("c1", "Child 1", folderId = "mn_folder", parentNoteId = "p1", order = 0),
            note("p2", "Parent 2", folderId = "mn_folder", parentNoteId = null, order = 1),
            note("c2", "Child 2", folderId = "mn_folder", parentNoteId = "p2", order = 0),
        )

        val tree = buildTree(listOf(folder), notes, emptyList(), emptyList(), FOLDER_MODE_STUDY)

        // When folder is expanded:
        val expandedRows = visibleStudyRows(tree, expanded = { it == "mn_folder" })
        assertEquals(5, expandedRows.size)

        assertEquals("mn_folder", expandedRows[0].item.id)
        assertEquals(0, expandedRows[0].depth)
        assertEquals(VaultTreeItemType.Folder, expandedRows[0].item.type)

        assertEquals("p1", expandedRows[1].item.id)
        assertEquals(1, expandedRows[1].depth)
        assertEquals(VaultTreeItemType.Note, expandedRows[1].item.type)

        assertEquals("c1", expandedRows[2].item.id)
        assertEquals(2, expandedRows[2].depth) // Indented beneath parent 1
        assertEquals(VaultTreeItemType.Note, expandedRows[2].item.type)

        assertEquals("p2", expandedRows[3].item.id)
        assertEquals(1, expandedRows[3].depth)
        assertEquals(VaultTreeItemType.Note, expandedRows[3].item.type)

        assertEquals("c2", expandedRows[4].item.id)
        assertEquals(2, expandedRows[4].depth) // Indented beneath parent 2
        assertEquals(VaultTreeItemType.Note, expandedRows[4].item.type)

        // When folder is collapsed:
        val collapsedRows = visibleStudyRows(tree, expanded = { false })
        assertEquals(1, collapsedRows.size)
        assertEquals("mn_folder", collapsedRows.single().item.id)
    }

    @Test
    fun `ordinary folders without sub-notes preserve their existing behaviour`() {
        val ordinary = folder("ord_folder", "General Notes")
        val notes = listOf(
            note("n1", "Note 1", folderId = "ord_folder", order = 0),
            note("n2", "Note 2", folderId = "ord_folder", order = 1),
        )

        val tree = buildTree(listOf(ordinary), notes, emptyList(), emptyList(), FOLDER_MODE_STUDY)
        val folderItem = tree.first { it.id == "ord_folder" }

        assertEquals(2, folderItem.count)
        assertEquals(listOf("n1", "n2"), folderItem.children.map { it.id })
        assertTrue(folderItem.children.all { it.children.isEmpty() })

        val expandedRows = visibleStudyRows(tree, expanded = { it == "ord_folder" })
        assertEquals(3, expandedRows.size)
        assertEquals(listOf("ord_folder", "n1", "n2"), expandedRows.map { it.item.id })
    }

    @Test
    fun `sorting preserves all 4 notes and child attachments across all sort modes`() {
        val folder = folder("mn_folder", "Muslim Notebook")
        val notes = listOf(
            note("p1", "Alpha", folderId = "mn_folder", parentNoteId = null, order = 0, updated = 500L),
            note("c1", "Sub Alpha", folderId = "mn_folder", parentNoteId = "p1", order = 0, updated = 600L),
            note("p2", "Beta", folderId = "mn_folder", parentNoteId = null, order = 1, updated = 400L),
            note("c2", "Sub Beta", folderId = "mn_folder", parentNoteId = "p2", order = 0, updated = 700L),
        )

        val tree = buildTree(listOf(folder), notes, emptyList(), emptyList(), FOLDER_MODE_STUDY)

        for (mode in StudySortMode.entries) {
            val sorted = tree.studySorted(mode)
            val sortedFolder = sorted.first { it.id == "mn_folder" }
            assertEquals("Sort mode $mode must preserve 4 notes count", 4, sortedFolder.count)
            assertEquals("Sort mode $mode must preserve 2 top level parent notes", 2, sortedFolder.children.size)

            val p1 = sortedFolder.children.first { it.id == "p1" }
            val p2 = sortedFolder.children.first { it.id == "p2" }
            assertEquals("Sub-note c1 must remain attached to p1 in mode $mode", listOf("c1"), p1.children.map { it.id })
            assertEquals("Sub-note c2 must remain attached to p2 in mode $mode", listOf("c2"), p2.children.map { it.id })
        }
    }

    @Test
    fun `reordering siblings stays isolated within parent without detaching child notes`() {
        val folder = folder("mn_folder", "Muslim Notebook")
        val notes = listOf(
            note("p1", "Parent 1", folderId = "mn_folder", parentNoteId = null, order = 0),
            note("c1", "Child 1", folderId = "mn_folder", parentNoteId = "p1", order = 0),
            note("p2", "Parent 2", folderId = "mn_folder", parentNoteId = null, order = 1),
            note("c2", "Child 2", folderId = "mn_folder", parentNoteId = "p2", order = 0),
        )

        val tree = buildTree(listOf(folder), notes, emptyList(), emptyList(), FOLDER_MODE_STUDY)
        val reordered = tree.moveStudySibling("p2", "p1")
        val reorderedFolder = reordered.first { it.id == "mn_folder" }

        // Parents swapped:
        assertEquals(listOf("p2", "p1"), reorderedFolder.children.map { it.id })
        // Children remain attached to their respective parents:
        assertEquals(listOf("c2"), reorderedFolder.children.first { it.id == "p2" }.children.map { it.id })
        assertEquals(listOf("c1"), reorderedFolder.children.first { it.id == "p1" }.children.map { it.id })
    }

    @Test
    fun `contract test - HomeScreen and Shell render nested note children`() {
        val homeSource = source("ui/screens/HomeScreen.kt")
        val corpusItemBlock = homeSource.substringAfter("private fun StudyCorpusItem(")
            .substringBefore("private enum class FolderDialogMode")

        // Verifies the child note recursion is present when item is a Note
        assertTrue(
            "HomeScreen.kt must recurse on item.children for notes",
            corpusItemBlock.contains("if (item.children.isNotEmpty())") &&
                corpusItemBlock.contains("item.children.forEach { child ->") &&
                corpusItemBlock.contains("depth = depth + 1"),
        )

        val shellSource = source("ui/components/VaultMobileWebShell.kt")
        val drawerNodeBlock = shellSource.substringAfter("private fun DrawerExplorerNode(")
            .substringBefore("private fun DrawerProfileHeader(")

        // Verifies the drawer explorer allows child note visibility
        assertTrue(
            "VaultMobileWebShell.kt must allow child notes to be visible in the drawer",
            drawerNodeBlock.contains("visible = (if (isFolder) expanded else true) && node.children.isNotEmpty()"),
        )

        val organizeSource = source("ui/screens/StudyOrganizeList.kt")
        assertTrue(
            "StudyOrganizeList.kt must include child notes in visible rows",
            organizeSource.contains("else if (item.type == VaultTreeItemType.Note && item.children.isNotEmpty()) visibleStudyRows(item.children, expanded, depth + 1)"),
        )
    }

    private fun collectAllIds(items: List<VaultTreeItem>): List<String> =
        items.flatMap { listOf(it.id) + collectAllIds(it.children) }
}
