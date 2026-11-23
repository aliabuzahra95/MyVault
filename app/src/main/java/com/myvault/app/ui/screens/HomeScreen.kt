package com.myvault.app.ui.screens

import android.net.Uri
import com.myvault.app.ui.components.BulkSelectionActions
import com.myvault.app.ui.viewmodel.BulkManagementViewModel
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.rounded.Check
import com.myvault.app.ui.model.StudySortMode
import com.myvault.app.ui.model.studySorted
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.myvault.app.data.local.entity.AttachmentEntity
import com.myvault.app.data.local.entity.FOLDER_MODE_NOTEBOOK
import com.myvault.app.data.local.entity.FOLDER_MODE_PERSONAL
import com.myvault.app.data.local.entity.FOLDER_MODE_STUDY
import com.myvault.app.data.local.entity.FolderEntity
import com.myvault.app.data.local.entity.NotebookStickyNoteEntity
import com.myvault.app.data.local.entity.NOTEBOOK_STICKY_COLOR_YELLOW
import com.myvault.app.ui.components.NotebookStickyNotesSection
import com.myvault.app.ui.components.NotebookStickyFormModal
import com.myvault.app.ui.components.NotebookStickyNotesViewAllModal
import com.myvault.app.data.quran.QuranReflectionItem
import com.myvault.app.ui.model.AttachmentSample
import com.myvault.app.ui.components.AttachmentThumbnail
import com.myvault.app.ui.components.CompactActionGroup
import com.myvault.app.ui.components.CompactPrimaryAction
import com.myvault.app.ui.components.CompactViewAction
import com.myvault.app.ui.components.CompactWorkspaceHeader
import com.myvault.app.ui.components.CorpusEmptyState
import com.myvault.app.ui.components.CorpusExpandedChildren
import com.myvault.app.ui.components.CorpusAction
import com.myvault.app.ui.components.CorpusActionGroup
import com.myvault.app.ui.components.CorpusActionSheet
import com.myvault.app.ui.components.CorpusFab
import com.myvault.app.ui.components.CorpusFolderRow
import com.myvault.app.ui.components.CorpusFolderColorSheet
import com.myvault.app.ui.components.CorpusHeader
import com.myvault.app.ui.components.CorpusLeafRow
import com.myvault.app.ui.components.CorpusPinnedItem
import com.myvault.app.ui.components.CorpusPinnedStrip
import com.myvault.app.ui.components.CorpusSearchSummary
import com.myvault.app.ui.components.FloatingActionMenu
import com.myvault.app.ui.components.FloatingAction
import com.myvault.app.ui.components.FloatingActionMenuExpansion
import com.myvault.app.ui.components.FloatingActionStackDefaults
import com.myvault.app.ui.components.FolderTreeRow
import com.myvault.app.ui.components.IconBtn
import com.myvault.app.ui.components.PinnedNoteCard
import com.myvault.app.ui.components.SearchBar
import com.myvault.app.ui.components.SearchResultCard
import com.myvault.app.ui.components.SearchResultData
import com.myvault.app.ui.components.SectionLabel
import com.myvault.app.ui.components.VaultActionModal
import com.myvault.app.ui.components.VaultConfirmModal
import com.myvault.app.ui.components.VaultFormModal
import com.myvault.app.ui.components.VaultModalAction
import com.myvault.app.ui.components.VaultTextField
import com.myvault.app.ui.components.VaultTopBar
import com.myvault.app.ui.components.VaultWorkspaceSwitcher
import com.myvault.app.ui.components.VaultTreeItem
import com.myvault.app.ui.components.VaultTreeItemType
import com.myvault.app.ui.theme.VaultSpacing
import com.myvault.app.ui.theme.VaultShapes
import com.myvault.app.ui.theme.VaultThemeTokens
import com.myvault.app.ui.util.openAttachment
import com.myvault.app.ui.viewmodel.HomeUiState

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onStudySortModeChange: (StudySortMode) -> Unit = {},
    onStudyReorder: suspend (List<String>) -> Boolean = { false },
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    workspaceTitle: String = "My Vault",
    onWorkspaceSelected: (String) -> Unit = {},
    workspaceOptions: List<String> = emptyList(),
    onSearchQueryChange: (String) -> Unit = {},
    onSettingsClick: () -> Unit,
    onFolderClick: (String) -> Unit,
    onNoteClick: (String) -> Unit,
    onNewNoteClick: (folderId: String?) -> Unit = {},
    onNewFolderClick: (parentId: String?, name: String, description: String?) -> Unit = { _, _, _ -> },
    onRenameFolderClick: (folderId: String, name: String, description: String?) -> Unit = { _, _, _ -> },
    onUpdateFolderColorClick: (folderId: String, colorKey: String?) -> Unit = { _, _ -> },
    onMoveFolderClick: (folderId: String, parentId: String?) -> Unit = { _, _ -> },
    onMoveFolderInOrderClick: (folderId: String, direction: Int) -> Unit = { _, _ -> },
    onMoveFolderToModeClick: (folderId: String, mode: String) -> Unit = { _, _ -> },
    onFolderExpandedChange: (folderId: String, expanded: Boolean) -> Unit = { _, _ -> },
    onPinnedExpandedChange: (Boolean) -> Unit = {},
    onDeleteFolderClick: (folderId: String) -> Unit = {},
    onRenameNoteClick: (noteId: String, title: String) -> Unit = { _, _ -> },
    onMoveNoteClick: (noteId: String, folderId: String?) -> Unit = { _, _ -> },
    onMoveNoteToModeClick: (noteId: String, mode: String) -> Unit = { _, _ -> },
    onDeleteNoteClick: (noteId: String) -> Unit = {},
    onSetNotePinnedClick: (noteId: String, pinned: Boolean) -> Unit = { _, _ -> },
    onSetNoteFolderPinnedClick: (noteId: String, pinned: Boolean) -> Unit = { _, _ -> },
    dashboardPinnedFolderIds: Set<String> = emptySet(),
    onSetDashboardFolderPinned: (String, Boolean) -> Unit = { _, _ -> },
    onSetNoteFavouriteClick: (noteId: String, favourite: Boolean) -> Unit = { _, _ -> },
    onCreateSubNoteClick: (parentNoteId: String) -> Unit = {},
    onNewStickyNoteClick: (folderId: String, text: String) -> Unit = { _, _ -> },
    onImportFileClick: (Uri) -> Unit = {},
    onAttachmentClick: (String) -> Unit = {},
    onOpenAttachmentsClick: () -> Unit = {},
    onQuranReflectionsClick: () -> Unit = {},
    onThemeClick: () -> Unit = {},
    onQuickBackupClick: () -> Unit = {},
    quickBackupRecommended: Boolean = false,
    dashboardFontSizeSp: Float = 14f,
    currentFolderMode: String = FOLDER_MODE_STUDY,
    fabBottomPadding: Dp = FloatingActionStackDefaults.fabBottomPadding,
    onCorpusSearchActiveChange: (Boolean) -> Unit = {},
    onCreateNotebookStickyNote: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onUpdateNotebookStickyNote: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onDeleteNotebookStickyNote: (String) -> Unit = {},
    onToggleNotebookStickyNoteProminence: (String) -> Unit = {},
    onMoveNotebookStickyNote: (String, Int) -> Unit = { _, _ -> },
    bulkManagement: BulkManagementViewModel? = null,
    bulkSelectionActive: Boolean = true,
) {
    val colors = VaultThemeTokens.colors
    BackHandler(enabled = uiState.searchQuery.isNotBlank()) {
        onSearchQueryChange("")
    }
    val context = LocalContext.current
    val isSearching = uiState.searchQuery.isNotBlank()
    var fabExpanded by remember { mutableStateOf(false) }
    BackHandler(enabled = fabExpanded) {
        fabExpanded = false
    }
    var folderDialogMode by remember { mutableStateOf<FolderDialogMode?>(null) }
    var newFolderName by remember { mutableStateOf("") }
    var folderDescriptionInput by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf<VaultTreeItem?>(null) }
    var folderActionsOpen by remember { mutableStateOf(false) }
    var moveFolderDialogOpen by remember { mutableStateOf(false) }
    var deleteFolderDialogOpen by remember { mutableStateOf(false) }
    var selectedNote by remember { mutableStateOf<VaultTreeItem?>(null) }
    var noteActionsOpen by remember { mutableStateOf(false) }
    var noteMoreActionsOpen by remember { mutableStateOf(false) }
    var folderMoreActionsOpen by remember { mutableStateOf(false) }
    var folderColorSheetOpen by remember { mutableStateOf(false) }
    var renameNoteDialogOpen by remember { mutableStateOf(false) }
    var moveNoteDialogOpen by remember { mutableStateOf(false) }
    var deleteNoteDialogOpen by remember { mutableStateOf(false) }
    var noteTitleInput by remember { mutableStateOf("") }
    var sortMenuOpen by remember { mutableStateOf(false) }
    val pinnedExpanded = uiState.pinnedExpanded
    var utilityMenuOpen by remember { mutableStateOf(false) }
    var studyCreateMenuOpen by remember { mutableStateOf(false) }
    var folderCreateMenuOpen by remember { mutableStateOf(false) }
    var stickyNoteDialogOpen by remember { mutableStateOf(false) }
    var stickyNoteInput by remember { mutableStateOf("") }
    var studySearchOpen by rememberSaveable { mutableStateOf(uiState.searchQuery.isNotBlank()) }
    LaunchedEffect(studySearchOpen) {
        onCorpusSearchActiveChange(studySearchOpen)
    }
    DisposableEffect(Unit) {
        onDispose { onCorpusSearchActiveChange(false) }
    }
    var quickBackupConfirmOpen by remember { mutableStateOf(false) }
    var manageMenuOpen by remember { mutableStateOf(false) }
    var manageRenameFolderOpen by remember { mutableStateOf(false) }
    var manageMoveFolderOpen by remember { mutableStateOf(false) }
    var manageDeleteFolderOpen by remember { mutableStateOf(false) }
    var managePinnedNotesOpen by remember { mutableStateOf(false) }
    var manageFavouriteNotesOpen by remember { mutableStateOf(false) }
    var manageSelectionMode by remember { mutableStateOf(false) }
    var noteOnlySelectionMode by remember { mutableStateOf(false) }
    var organizeMode by remember { mutableStateOf(false) }
    var moveSelectedNotesOpen by remember { mutableStateOf(false) }
    var deleteSelectedOpen by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(WorkspaceSortMode.FoldersFirst) }
    var newNotebookStickyOpen by remember { mutableStateOf(false) }
    var editingNotebookSticky by remember { mutableStateOf<NotebookStickyNoteEntity?>(null) }
    var viewAllNotebookStickiesOpen by remember { mutableStateOf(false) }
    var deletingNotebookSticky by remember { mutableStateOf<NotebookStickyNoteEntity?>(null) }
    val selectedItemIds = remember { mutableStateMapOf<String, Boolean>() }
    val selectedItems = remember(uiState.workspace, selectedItemIds.keys.toList()) {
        uiState.workspace.selectedTreeItems(selectedItemIds)
    }
    val selectedNotes = selectedItems.filter { it.type == VaultTreeItemType.Note }
    val selectedFolders = selectedItems.filter { it.type == VaultTreeItemType.Folder }
    fun clearSelectionMode() {
        selectedItemIds.clear()
        manageSelectionMode = false
        noteOnlySelectionMode = false
    }
    fun toggleSelectedItem(item: VaultTreeItem) {
        if (noteOnlySelectionMode && item.type != VaultTreeItemType.Note) return
        selectedItemIds.toggle(item.id)
        if (selectedItemIds.isEmpty()) clearSelectionMode()
    }
    fun toggleSelectedNote(note: VaultTreeItem) {
        if (note.type != VaultTreeItemType.Note) return
        selectedItemIds.toggle(note.id)
        if (selectedItemIds.isEmpty()) clearSelectionMode()
    }
    fun beginNoteSelection(note: VaultTreeItem) {
        if (note.type != VaultTreeItemType.Note) return
        selectedItemIds.clear()
        selectedItemIds[note.id] = true
        manageSelectionMode = true
        noteOnlySelectionMode = true
        noteActionsOpen = false
        folderActionsOpen = false
    }
    LaunchedEffect(bulkSelectionActive) {
        if (!bulkSelectionActive && noteOnlySelectionMode) clearSelectionMode()
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onImportFileClick)
    }
    val createActions = remember {
        listOf(
            FloatingAction("New Note", Icons.Rounded.Description),
            FloatingAction("New Folder", Icons.Rounded.CreateNewFolder),
            FloatingAction("Import File", Icons.Rounded.AttachFile),
        )
    }
    val isStudy = currentFolderMode == FOLDER_MODE_STUDY || currentFolderMode == FOLDER_MODE_NOTEBOOK
    val sortedWorkspace = remember(uiState.workspace, sortMode, uiState.studyOrganisation, organizeMode) {
        if (isStudy) uiState.workspace.studySorted(
            if (organizeMode) StudySortMode.Manual else uiState.studyOrganisation.sortMode,
            uiState.studyOrganisation.openedAt,
        ) else uiState.workspace.sortForMode(sortMode)
    }
    val displayedWorkspace = if (organizeMode && !isStudy) uiState.workspace else sortedWorkspace
    fun beginStudyOrganize() {
        selectedItemIds.clear()
        manageSelectionMode = false
        noteOnlySelectionMode = false
        studySearchOpen = false
        onSearchQueryChange("")
        onStudySortModeChange(StudySortMode.Manual)
        organizeMode = true
    }
    val rootFolders = displayedWorkspace.filter { it.type == VaultTreeItemType.Folder }
    val listState = rememberLazyListState()
    val folderExpansionPrefix = remember(currentFolderMode) { "home:$currentFolderMode:" }
    fun folderExpansionKey(folderId: String): String = "$folderExpansionPrefix$folderId"
    fun isFolderExpanded(folderId: String): Boolean = folderExpansionKey(folderId) in uiState.expandedFolderIds

    BackHandler(enabled = isStudy && studySearchOpen) {
        studySearchOpen = false
        onSearchQueryChange("")
    }
    BackHandler(enabled = manageSelectionMode && bulkSelectionActive) {
        clearSelectionMode()
    }

    val corpusTitle = if (currentFolderMode == FOLDER_MODE_NOTEBOOK) "Muslim Notebook" else "Study"

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(if (studySearchOpen) 1f else 0f)
            .background(colors.bg),
    ) {
        StudyMobileWebContent(
            uiState = uiState,
            displayedWorkspace = displayedWorkspace,
            searchQuery = uiState.searchQuery,
            onSearchQueryChange = onSearchQueryChange,
            searchOpen = studySearchOpen,
            onSearchOpen = { studySearchOpen = true },
            onSearchClose = {
                studySearchOpen = false
                onSearchQueryChange("")
            },
            isFolderExpanded = ::isFolderExpanded,
            onToggleFolder = { folder ->
                onFolderExpandedChange(folderExpansionKey(folder.id), !isFolderExpanded(folder.id))
            },
            onCreateInside = { folder ->
                selectedFolder = folder
                folderCreateMenuOpen = true
            },
            onOpenNote = onNoteClick,
            onMore = { item ->
                if (manageSelectionMode) {
                    toggleSelectedItem(item)
                } else if (item.type == VaultTreeItemType.Folder) {
                    selectedFolder = item
                    folderActionsOpen = true
                } else {
                    selectedNote = item
                    noteActionsOpen = true
                }
            },
            selectionMode = manageSelectionMode,
            selectedItemIds = selectedItemIds.keys,
            onToggleNoteSelection = ::toggleSelectedNote,
            onBeginNoteSelection = ::beginNoteSelection,
            organizeMode = organizeMode,
            onDoneOrganizing = { organizeMode = false },
            studyOrganisationEnabled = isStudy,
            onReorder = onStudyReorder,
            listState = listState,
            corpusTitle = corpusTitle,
            currentFolderMode = currentFolderMode,
            onNewStickyClick = { newNotebookStickyOpen = true },
            onViewAllStickiesClick = { viewAllNotebookStickiesOpen = true },
            onStickyClick = { editingNotebookSticky = it },
        )
        if (bulkManagement != null) {
            val moveTargets = remember(uiState.workspace, corpusTitle) {
                listOf(null to corpusTitle) + uiState.workspace.flatMap { it.flattenFolderPaths() }
            }
            BulkSelectionActions(
                selectedIds = if (noteOnlySelectionMode && bulkSelectionActive) selectedNotes.map { it.id } else emptyList(),
                moveTargets = moveTargets,
                notes = true,
                onMove = { ids, folder -> bulkManagement.moveNotes(ids, currentFolderMode, folder) },
                onDelete = { ids -> bulkManagement.deleteNotes(ids, currentFolderMode) },
                onExport = { ids, format -> bulkManagement.exportNotes(ids, currentFolderMode, format) },
                onDone = ::clearSelectionMode,
                modifier = Modifier.align(Alignment.BottomCenter).padding(
                    start = 14.dp, end = 14.dp, bottom = fabBottomPadding.coerceAtLeast(18.dp),
                ),
            )
        }
        if (manageSelectionMode && (bulkManagement == null || !noteOnlySelectionMode)) {
            SelectionManageBar(
                selectedCount = selectedItems.size,
                selectedNoteCount = selectedNotes.size,
                showExtendedActions = !noteOnlySelectionMode,
                onMoveNotes = { moveSelectedNotesOpen = true },
                onPinNotes = {
                    selectedNotes.forEach { onSetNotePinnedClick(it.id, true) }
                    clearSelectionMode()
                },
                onFavouriteNotes = {
                    selectedNotes.forEach { onSetNoteFavouriteClick(it.id, true) }
                    clearSelectionMode()
                },
                onDelete = { deleteSelectedOpen = true },
                onDone = ::clearSelectionMode,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (fabBottomPadding < 18.dp) 18.dp else fabBottomPadding),
            )
        } else if (!manageSelectionMode && !organizeMode) {
            CorpusFab(
                onClick = { studyCreateMenuOpen = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = if (fabBottomPadding < 18.dp) 18.dp else fabBottomPadding),
            )
        }
    }

    if (studyCreateMenuOpen) {
        PremiumActionDialog(
            title = "Add to Study",
            onDismiss = { studyCreateMenuOpen = false },
            actions = listOf(
                PremiumAction("New note", Icons.AutoMirrored.Rounded.NoteAdd, section = "CREATE") {
                    studyCreateMenuOpen = false
                    onNewNoteClick(null)
                },
                PremiumAction("New folder", Icons.Rounded.CreateNewFolder, section = "CREATE") {
                    studyCreateMenuOpen = false
                    selectedFolder = null
                    newFolderName = ""
                    folderDescriptionInput = ""
                    folderDialogMode = FolderDialogMode.CreateRoot
                },
                PremiumAction("Import file", Icons.Rounded.AttachFile, section = "CREATE") {
                    studyCreateMenuOpen = false
                    importPicker.launch(arrayOf("*/*"))
                },
                PremiumAction("Organise existing items", Icons.Rounded.SwapVert, section = "ORGANISE") {
                    studyCreateMenuOpen = false
                    manageMenuOpen = true
                },
            ),
        )
    }

    if (folderCreateMenuOpen && selectedFolder != null) {
        val folder = selectedFolder
        PremiumActionDialog(
            title = "Add inside ${folder?.name.orEmpty()}",
            onDismiss = { folderCreateMenuOpen = false },
            actions = listOf(
                PremiumAction("New note", Icons.AutoMirrored.Rounded.NoteAdd) {
                    folderCreateMenuOpen = false
                    onNewNoteClick(folder?.id)
                },
                PremiumAction("New subfolder", Icons.Rounded.CreateNewFolder) {
                    folderCreateMenuOpen = false
                    newFolderName = ""
                    folderDescriptionInput = ""
                    folderDialogMode = FolderDialogMode.CreateSubfolder
                },
                PremiumAction("New sticky note", Icons.Rounded.Description) {
                    folderCreateMenuOpen = false
                    stickyNoteInput = ""
                    stickyNoteDialogOpen = true
                },
            ),
        )
    }

    if (isStudy && folderActionsOpen && selectedFolder != null) {
        val folder = selectedFolder!!
        PremiumActionDialog(folder.name, showDescriptions = false, onDismiss = { folderActionsOpen = false }, actions = listOf(
            PremiumAction(if (folder.id in dashboardPinnedFolderIds) "Unpin from Dashboard" else "Pin to Dashboard", Icons.Rounded.PushPin) {
                folderActionsOpen = false; onSetDashboardFolderPinned(folder.id, folder.id !in dashboardPinnedFolderIds)
            },
            PremiumAction("New note", Icons.AutoMirrored.Rounded.NoteAdd) { folderActionsOpen = false; onNewNoteClick(folder.id) },
            PremiumAction("New subfolder", Icons.Rounded.CreateNewFolder) {
                folderActionsOpen = false
                newFolderName = ""
                folderDescriptionInput = ""
                folderDialogMode = FolderDialogMode.CreateSubfolder
            },
            PremiumAction("Rename / Edit description", Icons.Rounded.DriveFileRenameOutline) {
                folderActionsOpen = false
                newFolderName = folder.name
                folderDescriptionInput = folder.description.orEmpty()
                folderDialogMode = FolderDialogMode.Rename
            },
            PremiumAction("Change colour", Icons.Rounded.Palette) { folderActionsOpen = false; folderColorSheetOpen = true },
            PremiumAction("Sort / Organize", Icons.Rounded.SwapVert) { folderActionsOpen = false; sortMenuOpen = true },
            PremiumAction("Move", Icons.Rounded.Folder) { folderActionsOpen = false; moveFolderDialogOpen = true },
            PremiumAction("Move to Personal workspace", Icons.Rounded.LocalOffer) { folderActionsOpen = false; onMoveFolderToModeClick(folder.id, FOLDER_MODE_PERSONAL) },
            PremiumAction("Delete", Icons.Rounded.Delete, destructive = true, section = "") { folderActionsOpen = false; deleteFolderDialogOpen = true },
        ))
    }

    if (!isStudy && folderActionsOpen && selectedFolder != null) {
        val folder = selectedFolder
        val oppositeMode = if (currentFolderMode == FOLDER_MODE_PERSONAL) FOLDER_MODE_STUDY else FOLDER_MODE_PERSONAL
        val oppositeModeLabel = if (oppositeMode == FOLDER_MODE_PERSONAL) "Personal Workspace" else "Islamic Corpus"
        PremiumActionDialog(
            title = folder?.name.orEmpty(),
            onDismiss = { folderActionsOpen = false },
            actions = listOf(
                PremiumAction(if (folder?.id in dashboardPinnedFolderIds) "Unpin from Dashboard" else "Pin to Dashboard", Icons.Rounded.PushPin) {
                    folder?.let { onSetDashboardFolderPinned(it.id, it.id !in dashboardPinnedFolderIds) }
                    folderActionsOpen = false
                },
                PremiumAction("Open", Icons.Rounded.FolderOpen) {
                    folderActionsOpen = false
                    folder?.let {
                        onFolderExpandedChange(folderExpansionKey(it.id), !isFolderExpanded(it.id))
                    }
                },
                PremiumAction("New note", Icons.AutoMirrored.Rounded.NoteAdd) {
                    folderActionsOpen = false
                    onNewNoteClick(folder?.id)
                },
                PremiumAction("+ Subfolder", Icons.Rounded.CreateNewFolder) {
                    folderActionsOpen = false
                    newFolderName = ""
                    folderDescriptionInput = ""
                    folderDialogMode = FolderDialogMode.CreateSubfolder
                },
                PremiumAction("Move", Icons.Rounded.Folder) {
                    folderActionsOpen = false
                    moveFolderDialogOpen = true
                },
                PremiumAction("Delete", Icons.Rounded.Delete, destructive = true) {
                    folderActionsOpen = false
                    deleteFolderDialogOpen = true
                },
                PremiumAction("More actions", Icons.Rounded.MoreHoriz) {
                    folderActionsOpen = false
                    folderMoreActionsOpen = true
                },
            ),
        )
    }

    if (folderMoreActionsOpen && selectedFolder != null) {
        val folder = selectedFolder
        val oppositeMode = if (currentFolderMode == FOLDER_MODE_PERSONAL) FOLDER_MODE_STUDY else FOLDER_MODE_PERSONAL
        val oppositeModeLabel = if (oppositeMode == FOLDER_MODE_PERSONAL) "Personal Workspace" else "Islamic Corpus"
        PremiumActionDialog(
            title = "More actions",
            onDismiss = { folderMoreActionsOpen = false },
            actions = listOf(
                PremiumAction("Rename / edit description", Icons.Rounded.DriveFileRenameOutline) {
                    folderMoreActionsOpen = false
                    newFolderName = folder?.name.orEmpty()
                    folderDescriptionInput = folder?.description.orEmpty()
                    folderDialogMode = FolderDialogMode.Rename
                },
                PremiumAction("Change colour", Icons.Rounded.Palette) {
                    folderMoreActionsOpen = false
                    folderColorSheetOpen = true
                },
                PremiumAction("Organise", Icons.Rounded.SwapVert) {
                    folderMoreActionsOpen = false
                    selectedItemIds.clear()
                    manageSelectionMode = false
                    sortMode = WorkspaceSortMode.FoldersFirst
                    organizeMode = true
                },
                PremiumAction("Move to $oppositeModeLabel", Icons.Rounded.LocalOffer) {
                    folderMoreActionsOpen = false
                    folder?.let { onMoveFolderToModeClick(it.id, oppositeMode) }
                },
            ),
        )
    }

    if (folderColorSheetOpen && selectedFolder != null) {
        val folder = selectedFolder
        CorpusFolderColorSheet(
            folderName = folder?.name.orEmpty(),
            selectedColorKey = folder?.colorKey,
            onBack = {
                folderColorSheetOpen = false
                if (isStudy) folderActionsOpen = true else folderMoreActionsOpen = true
            },
            onDismiss = { folderColorSheetOpen = false },
            onSelect = { colorKey ->
                folder?.let { onUpdateFolderColorClick(it.id, colorKey) }
                folderColorSheetOpen = false
            },
        )
    }

    if (utilityMenuOpen) {
        PremiumActionDialog(
            title = "Manage workspace",
            onDismiss = { utilityMenuOpen = false },
            actions = listOf(
                PremiumAction("Sort workspace", Icons.Rounded.SortByAlpha) {
                    utilityMenuOpen = false
                    sortMenuOpen = true
                },
                PremiumAction("Manage workspace", Icons.Rounded.SwapVert) {
                    utilityMenuOpen = false
                    manageMenuOpen = true
                },
            ),
        )
    }

    if (quickBackupConfirmOpen) {
        AlertDialog(
            onDismissRequest = { quickBackupConfirmOpen = false },
            containerColor = colors.elevated,
            tonalElevation = 0.dp,
            title = { Text("Push to Google Drive?") },
            text = {
                Text(
                    "This will push this device's latest vault to Google Drive. Make sure this phone has your latest notes before continuing.",
                    color = colors.textSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        quickBackupConfirmOpen = false
                        onQuickBackupClick()
                    },
                ) {
                    Text("Push now")
                }
            },
            dismissButton = {
                TextButton(onClick = { quickBackupConfirmOpen = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (isStudy && noteActionsOpen && selectedNote != null) {
        val note = selectedNote!!
        PremiumActionDialog(note.name, showDescriptions = false, onDismiss = { noteActionsOpen = false }, actions = listOf(
            PremiumAction("Rename", Icons.Rounded.DriveFileRenameOutline) { noteActionsOpen = false; noteTitleInput = note.name; renameNoteDialogOpen = true },
            PremiumAction("Create sub-note", Icons.AutoMirrored.Rounded.NoteAdd) { noteActionsOpen = false; onCreateSubNoteClick(note.id) },
            PremiumAction(if (note.pinned) "Unpin from Dashboard" else "Pin to Dashboard", Icons.Rounded.PushPin) { noteActionsOpen = false; onSetNotePinnedClick(note.id, !note.pinned) },
            PremiumAction(if (note.favourite) "Unfavourite" else "Favourite", Icons.Rounded.Star) { noteActionsOpen = false; onSetNoteFavouriteClick(note.id, !note.favourite) },
            PremiumAction(if (note.folderPinned) "Unpin within folder" else "Pin within folder", Icons.Rounded.PushPin) { noteActionsOpen = false; onSetNoteFolderPinnedClick(note.id, !note.folderPinned) },
            PremiumAction("Sort / Organize", Icons.Rounded.SwapVert) { noteActionsOpen = false; sortMenuOpen = true },
            PremiumAction("Select multiple", Icons.Rounded.CheckCircle) { beginNoteSelection(note) },
            PremiumAction("Move", Icons.Rounded.Folder) { noteActionsOpen = false; moveNoteDialogOpen = true },
            PremiumAction("Move to Personal workspace", Icons.Rounded.LocalOffer) { noteActionsOpen = false; onMoveNoteToModeClick(note.id, FOLDER_MODE_PERSONAL) },
            PremiumAction("Delete", Icons.Rounded.Delete, destructive = true, section = "") { noteActionsOpen = false; deleteNoteDialogOpen = true },
        ))
    }

    if (!isStudy && noteActionsOpen && selectedNote != null) {
        val note = selectedNote
        val oppositeMode = if (currentFolderMode == FOLDER_MODE_PERSONAL) FOLDER_MODE_STUDY else FOLDER_MODE_PERSONAL
        val oppositeModeLabel = if (oppositeMode == FOLDER_MODE_PERSONAL) "Personal Workspace" else "Islamic Corpus"
        PremiumActionDialog(
            title = note?.name.orEmpty(),
            onDismiss = { noteActionsOpen = false },
            actions = listOf(
                PremiumAction("Open", Icons.Rounded.Description) {
                    noteActionsOpen = false
                    note?.let { onNoteClick(it.id) }
                },
                PremiumAction("Create sub-note", Icons.AutoMirrored.Rounded.NoteAdd) {
                    note?.let { onCreateSubNoteClick(it.id) }
                    noteActionsOpen = false
                },
                PremiumAction("Move", Icons.Rounded.Folder) {
                    noteActionsOpen = false
                    moveNoteDialogOpen = true
                },
                PremiumAction(if (note?.pinned == true) "Unpin from Dashboard" else "Pin to Dashboard", Icons.Rounded.PushPin) {
                    note?.let { onSetNotePinnedClick(it.id, !it.pinned) }
                    noteActionsOpen = false
                },
                PremiumAction("Delete", Icons.Rounded.Delete, destructive = true) {
                    noteActionsOpen = false
                    deleteNoteDialogOpen = true
                },
                PremiumAction("More actions", Icons.Rounded.MoreHoriz) {
                    noteActionsOpen = false
                    noteMoreActionsOpen = true
                },
            ),
        )
    }

    if (noteMoreActionsOpen && selectedNote != null) {
        val note = selectedNote
        val oppositeMode = if (currentFolderMode == FOLDER_MODE_PERSONAL) FOLDER_MODE_STUDY else FOLDER_MODE_PERSONAL
        val oppositeModeLabel = if (oppositeMode == FOLDER_MODE_PERSONAL) "Personal Workspace" else "Islamic Corpus"
        PremiumActionDialog(
            title = "More actions",
            onDismiss = { noteMoreActionsOpen = false },
            actions = listOf(
                PremiumAction("Rename", Icons.Rounded.DriveFileRenameOutline) {
                    noteMoreActionsOpen = false
                    noteTitleInput = note?.name.orEmpty()
                    renameNoteDialogOpen = true
                },
                PremiumAction(if (note?.favourite == true) "Unfavourite" else "Favourite", Icons.Rounded.Star) {
                    note?.let { onSetNoteFavouriteClick(it.id, !it.favourite) }
                    noteMoreActionsOpen = false
                },
                PremiumAction(
                    if (note?.folderPinned == true) "Unpin within folder" else "Pin within folder",
                    Icons.Rounded.PushPin,
                ) {
                    note?.let { onSetNoteFolderPinnedClick(it.id, !it.folderPinned) }
                    noteMoreActionsOpen = false
                },
                PremiumAction("Move to $oppositeModeLabel", Icons.Rounded.LocalOffer) {
                    note?.let { onMoveNoteToModeClick(it.id, oppositeMode) }
                    noteMoreActionsOpen = false
                },
            ),
        )
    }

    if (stickyNoteDialogOpen && selectedFolder != null) {
        VaultFormModal(
            title = "New sticky note",
            confirmLabel = "Create",
            enabled = stickyNoteInput.isNotBlank(),
            icon = Icons.Rounded.Description,
            onDismiss = { stickyNoteDialogOpen = false },
            onConfirm = {
                selectedFolder?.let { onNewStickyNoteClick(it.id, stickyNoteInput) }
                stickyNoteInput = ""
                stickyNoteDialogOpen = false
            },
        ) {
            VaultTextField(
                value = stickyNoteInput,
                onValueChange = { stickyNoteInput = it },
                label = "Sticky note",
                singleLine = false,
            )
        }
    }

    if (moveNoteDialogOpen && selectedNote != null) {
        val note = selectedNote
        val targets = remember(uiState.workspace) {
            listOf(null to "My Vault") + uiState.workspace.flatMap { it.flattenFolderPaths() }
        }
        PremiumActionDialog(
            title = "Move ${note?.name.orEmpty()}",
            onDismiss = { moveNoteDialogOpen = false },
            actions = targets.map { (targetId, label) ->
                PremiumAction(label = label, icon = Icons.Rounded.Folder) {
                    note?.let { onMoveNoteClick(it.id, targetId) }
                    moveNoteDialogOpen = false
                }
            },
        )
    }

    if (renameNoteDialogOpen && selectedNote != null) {
        VaultFormModal(
            title = "Rename note",
            confirmLabel = "Save",
            enabled = noteTitleInput.isNotBlank(),
            icon = Icons.Rounded.Description,
            onDismiss = { renameNoteDialogOpen = false },
            onConfirm = {
                selectedNote?.let { onRenameNoteClick(it.id, noteTitleInput) }
                noteTitleInput = ""
                renameNoteDialogOpen = false
            },
        ) {
            VaultTextField(
                value = noteTitleInput,
                onValueChange = { noteTitleInput = it },
                label = "Note title",
                singleLine = true,
            )
        }
    }

    if (deleteNoteDialogOpen && selectedNote != null) {
        val note = selectedNote
        VaultConfirmModal(
            title = "Move ${note?.name.orEmpty()}?",
            message = "This note will move to Recently Deleted. You can restore it from Settings.",
            confirmLabel = "Move",
            dismissLabel = "Keep",
            icon = Icons.Rounded.Delete,
            destructive = true,
            onDismiss = { deleteNoteDialogOpen = false },
            onConfirm = {
                note?.let { onDeleteNoteClick(it.id) }
                deleteNoteDialogOpen = false
                selectedNote = null
            },
        )
    }

    if (moveFolderDialogOpen && selectedFolder != null) {
        val folder = selectedFolder
        val targets = remember(uiState.workspace, folder?.id) {
            listOf(null to "My Vault") + uiState.workspace
                .flatMap { it.flattenFolderPathItems() }
                .filterNot { (target, _) -> target.id == folder?.id || target.containsFolder(folder?.id.orEmpty()) }
                .map { (target, path) -> target.id to path }
        }
        PremiumActionDialog(
            title = "Move ${folder?.name.orEmpty()}",
            onDismiss = { moveFolderDialogOpen = false },
            actions = targets.map { (targetId, label) ->
                PremiumAction(label = label, icon = Icons.Rounded.Folder) {
                    folder?.let { onMoveFolderClick(it.id, targetId) }
                    moveFolderDialogOpen = false
                }
            },
        )
    }

    if (deleteFolderDialogOpen && selectedFolder != null) {
        val folder = selectedFolder
        VaultConfirmModal(
            title = "Move ${folder?.name.orEmpty()}?",
            message = "This will also move its subfolders and notes to Recently Deleted. You can restore them from Settings.",
            confirmLabel = "Move",
            dismissLabel = "Keep",
            icon = Icons.Rounded.Delete,
            destructive = true,
            onDismiss = { deleteFolderDialogOpen = false },
            onConfirm = {
                folder?.let { onDeleteFolderClick(it.id) }
                deleteFolderDialogOpen = false
                selectedFolder = null
            },
        )
    }

    if (sortMenuOpen && isStudy) {
        PremiumActionDialog("Sort / Organize", showDescriptions = false, onDismiss = { sortMenuOpen = false }, actions =
            StudySortMode.entries.map { mode ->
                PremiumAction(mode.label, if (mode == uiState.studyOrganisation.sortMode) Icons.Rounded.Check else Icons.Rounded.SortByAlpha) {
                    sortMenuOpen = false
                    onStudySortModeChange(mode)
                    if (mode == StudySortMode.Manual) beginStudyOrganize() else organizeMode = false
                }
            },
        )
    }
    if (sortMenuOpen && !isStudy) {
        PremiumActionDialog(
            title = "Sort workspace",
            onDismiss = { sortMenuOpen = false },
            actions = listOf(
                PremiumAction("Name", Icons.Rounded.SortByAlpha) {
                    sortMode = WorkspaceSortMode.Name
                    sortMenuOpen = false
                },
                PremiumAction("Recently edited", Icons.Rounded.Update) {
                    sortMode = WorkspaceSortMode.RecentlyEdited
                    sortMenuOpen = false
                },
                PremiumAction("Folders first", Icons.Rounded.Folder) {
                    sortMode = WorkspaceSortMode.FoldersFirst
                    sortMenuOpen = false
                },
            ),
        )
    }

    if (manageMenuOpen) {
        PremiumActionDialog(
            title = "Manage workspace",
            onDismiss = { manageMenuOpen = false },
            actions = listOf(
                PremiumAction("Select items", Icons.Rounded.CheckCircle) {
                    selectedItemIds.clear()
                    manageSelectionMode = true
                    noteOnlySelectionMode = false
                    manageMenuOpen = false
                },
                PremiumAction("Organise folders", Icons.Rounded.SwapVert) {
                    selectedItemIds.clear()
                    manageSelectionMode = false
                    sortMode = WorkspaceSortMode.FoldersFirst
                    organizeMode = true
                    manageMenuOpen = false
                },
                PremiumAction("Rename folder", Icons.Rounded.DriveFileRenameOutline) {
                    manageMenuOpen = false
                    manageRenameFolderOpen = true
                },
                PremiumAction("Move folder", Icons.Rounded.Folder) {
                    manageMenuOpen = false
                    manageMoveFolderOpen = true
                },
                PremiumAction("Delete folder", Icons.Rounded.Delete, destructive = true) {
                    manageMenuOpen = false
                    manageDeleteFolderOpen = true
                },
                PremiumAction("Pinned notes", Icons.Rounded.PushPin) {
                    manageMenuOpen = false
                    managePinnedNotesOpen = true
                },
                PremiumAction("Favourites", Icons.Rounded.Star) {
                    manageMenuOpen = false
                    manageFavouriteNotesOpen = true
                },
            ),
        )
    }

    if (moveSelectedNotesOpen) {
        val targets = remember(uiState.workspace) {
            listOf(null to "My Vault") + uiState.workspace.flatMap { it.flattenFolderPaths() }
        }
        PremiumActionDialog(
            title = "Move ${selectedNotes.size} note${if (selectedNotes.size == 1) "" else "s"}",
            onDismiss = { moveSelectedNotesOpen = false },
            actions = if (selectedNotes.isEmpty()) {
                listOf(PremiumAction("Select notes first", Icons.Rounded.Description) {})
            } else {
                targets.map { (targetId, label) ->
                    PremiumAction(label = label, icon = Icons.Rounded.Folder) {
                        selectedNotes.forEach { onMoveNoteClick(it.id, targetId) }
                        clearSelectionMode()
                        moveSelectedNotesOpen = false
                    }
                }
            },
        )
    }

    if (deleteSelectedOpen) {
        VaultConfirmModal(
            title = "Move selected items?",
            message = "This will move ${selectedFolders.size} folder${if (selectedFolders.size == 1) "" else "s"} " +
                "and ${selectedNotes.size} note${if (selectedNotes.size == 1) "" else "s"} to Recently Deleted.",
            confirmLabel = "Move",
            dismissLabel = "Keep",
            icon = Icons.Rounded.Delete,
            destructive = true,
            onDismiss = { deleteSelectedOpen = false },
            onConfirm = {
                selectedNotes.forEach { onDeleteNoteClick(it.id) }
                selectedFolders.forEach { onDeleteFolderClick(it.id) }
                clearSelectionMode()
                deleteSelectedOpen = false
            },
        )
    }

    if (manageRenameFolderOpen) {
        val folders = remember(uiState.workspace) { uiState.workspace.flatMap { it.flattenFolders() } }
        PremiumActionDialog(
            title = "Rename folder",
            onDismiss = { manageRenameFolderOpen = false },
            actions = folders.toPremiumFolderActions(Icons.Rounded.DriveFileRenameOutline) { folder ->
                selectedFolder = folder
                newFolderName = folder.name
                folderDescriptionInput = folder.description.orEmpty()
                manageRenameFolderOpen = false
                folderDialogMode = FolderDialogMode.Rename
            },
        )
    }

    if (manageMoveFolderOpen) {
        val folders = remember(uiState.workspace) { uiState.workspace.flatMap { it.flattenFolderPathItems() } }
        PremiumActionDialog(
            title = "Move folder",
            onDismiss = { manageMoveFolderOpen = false },
            actions = folders.toPremiumFolderPathActions(Icons.Rounded.Folder) { folder ->
                selectedFolder = folder
                manageMoveFolderOpen = false
                moveFolderDialogOpen = true
            },
        )
    }

    if (manageDeleteFolderOpen) {
        val folders = remember(uiState.workspace) { uiState.workspace.flatMap { it.flattenFolders() } }
        PremiumActionDialog(
            title = "Delete folder",
            onDismiss = { manageDeleteFolderOpen = false },
            actions = folders.toPremiumFolderActions(Icons.Rounded.Delete, destructive = true) { folder ->
                selectedFolder = folder
                manageDeleteFolderOpen = false
                deleteFolderDialogOpen = true
            },
        )
    }

    if (managePinnedNotesOpen) {
        val pinnedNotes = remember(uiState.workspace) {
            uiState.workspace.flatMap { it.flattenNotes() }.filter { it.pinned }
        }
        PremiumActionDialog(
            title = "Pinned notes",
            onDismiss = { managePinnedNotesOpen = false },
            actions = pinnedNotes.toPremiumNoteActions(Icons.Rounded.PushPin, emptyLabel = "No pinned notes") { note ->
                onSetNotePinnedClick(note.id, false)
                managePinnedNotesOpen = false
            },
        )
    }

    if (manageFavouriteNotesOpen) {
        val favouriteNotes = remember(uiState.workspace) {
            uiState.workspace.flatMap { it.flattenNotes() }.filter { it.favourite }
        }
        PremiumActionDialog(
            title = "Favourites",
            onDismiss = { manageFavouriteNotesOpen = false },
            actions = favouriteNotes.toPremiumNoteActions(Icons.Rounded.Star, emptyLabel = "No favourite notes") { note ->
                onSetNoteFavouriteClick(note.id, false)
                manageFavouriteNotesOpen = false
            },
        )
    }

    val dialogMode = folderDialogMode
    if (dialogMode != null) {
        VaultFormModal(
            title = when (dialogMode) {
                FolderDialogMode.CreateRoot -> "New folder"
                FolderDialogMode.CreateSubfolder -> "New subfolder"
                FolderDialogMode.Rename -> "Rename folder"
            },
            confirmLabel = if (dialogMode == FolderDialogMode.Rename) "Save" else "Create",
            enabled = newFolderName.isNotBlank(),
            icon = Icons.Rounded.Folder,
            onDismiss = { folderDialogMode = null },
            onConfirm = {
                when (dialogMode) {
                    FolderDialogMode.CreateRoot -> onNewFolderClick(null, newFolderName, folderDescriptionInput)
                    FolderDialogMode.CreateSubfolder -> onNewFolderClick(selectedFolder?.id, newFolderName, folderDescriptionInput)
                    FolderDialogMode.Rename -> selectedFolder?.let {
                        onRenameFolderClick(it.id, newFolderName, folderDescriptionInput)
                    }
                }
                newFolderName = ""
                folderDescriptionInput = ""
                folderDialogMode = null
            },
        ) {
            VaultTextField(
                value = newFolderName,
                onValueChange = { newFolderName = it },
                label = "Folder name",
                singleLine = true,
            )
            VaultTextField(
                value = folderDescriptionInput,
                onValueChange = { folderDescriptionInput = it },
                label = "Description (optional)",
                minLines = 2,
                maxLines = 3,
            )
        }
    }

    if (newNotebookStickyOpen) {
        val prominentCount = uiState.notebookStickyNotes.count { it.isProminent }
        NotebookStickyFormModal(
            title = "New sticky note",
            initialText = "",
            initialColorPreset = NOTEBOOK_STICKY_COLOR_YELLOW,
            initialIsProminent = prominentCount < 2,
            confirmLabel = "Create",
            onDismiss = { newNotebookStickyOpen = false },
            onConfirm = { text, color, isProminent ->
                onCreateNotebookStickyNote(text, color, isProminent)
                newNotebookStickyOpen = false
            },
        )
    }

    editingNotebookSticky?.let { sticky ->
        NotebookStickyFormModal(
            title = "Edit sticky note",
            initialText = sticky.text,
            initialColorPreset = sticky.colorPreset,
            initialIsProminent = sticky.isProminent,
            confirmLabel = "Save",
            onDismiss = { editingNotebookSticky = null },
            onConfirm = { text, color, isProminent ->
                onUpdateNotebookStickyNote(sticky.id, text, color, isProminent)
                editingNotebookSticky = null
            },
            destructiveLabel = "Delete",
            onDestructive = {
                deletingNotebookSticky = sticky
                editingNotebookSticky = null
            },
        )
    }

    if (viewAllNotebookStickiesOpen) {
        NotebookStickyNotesViewAllModal(
            notes = uiState.notebookStickyNotes,
            onDismiss = { viewAllNotebookStickiesOpen = false },
            onNewNoteClick = {
                viewAllNotebookStickiesOpen = false
                newNotebookStickyOpen = true
            },
            onNoteClick = {
                viewAllNotebookStickiesOpen = false
                editingNotebookSticky = it
            },
            onToggleProminence = onToggleNotebookStickyNoteProminence,
            onMoveNote = onMoveNotebookStickyNote,
            onDeleteNote = {
                viewAllNotebookStickiesOpen = false
                deletingNotebookSticky = it
            },
        )
    }

    deletingNotebookSticky?.let { sticky ->
        VaultConfirmModal(
            title = "Delete sticky note?",
            message = "Are you sure you want to delete this sticky note? This action cannot be undone.",
            confirmLabel = "Delete",
            dismissLabel = "Cancel",
            icon = Icons.Rounded.Delete,
            onDismiss = { deletingNotebookSticky = null },
            onConfirm = {
                onDeleteNotebookStickyNote(sticky.id)
                deletingNotebookSticky = null
            },
        )
    }
}

@Composable
private fun StudyMobileWebContent(
    uiState: HomeUiState,
    displayedWorkspace: List<VaultTreeItem>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchOpen: Boolean,
    onSearchOpen: () -> Unit,
    onSearchClose: () -> Unit,
    isFolderExpanded: (String) -> Boolean,
    onToggleFolder: (VaultTreeItem) -> Unit,
    onCreateInside: (VaultTreeItem) -> Unit,
    onOpenNote: (String) -> Unit,
    onMore: (VaultTreeItem) -> Unit,
    selectionMode: Boolean,
    selectedItemIds: Set<String>,
    onToggleNoteSelection: (VaultTreeItem) -> Unit,
    onBeginNoteSelection: (VaultTreeItem) -> Unit,
    organizeMode: Boolean,
    onDoneOrganizing: () -> Unit,
    studyOrganisationEnabled: Boolean,
    onReorder: suspend (List<String>) -> Boolean,
    listState: LazyListState,
    corpusTitle: String = "Study",
    currentFolderMode: String = FOLDER_MODE_STUDY,
    onNewStickyClick: () -> Unit = {},
    onViewAllStickiesClick: () -> Unit = {},
    onStickyClick: (NotebookStickyNoteEntity) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = VaultThemeTokens.colors
    val allFolders = remember(uiState.workspace) { uiState.workspace.flatMap { it.flattenFolders() } }
    val allNotes = remember(uiState.workspace) {
        uiState.workspace.flatMap { it.flattenNotes() }.distinctBy { it.id }
    }
    val pinnedNotes = remember(allNotes) { allNotes.filter { it.pinned }.take(3) }
    val searching = searchQuery.isNotBlank()
    val matchingFolders = remember(allFolders, searchQuery) {
        if (!searching) emptyList() else allFolders.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }
    val matchingNotes = remember(allNotes, searchQuery) {
        if (!searching) emptyList() else allNotes.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    if (organizeMode && studyOrganisationEnabled) {
        StudyOrganizeList(
            workspace = displayedWorkspace,
            listState = listState,
            expanded = isFolderExpanded,
            onToggle = onToggleFolder,
            onPersist = onReorder,
            onDone = onDoneOrganizing,
            showFullTitle = uiState.showFullNoteTitles,
            header = {
                CorpusHeader(corpusTitle, "${allFolders.size} folders · ${allNotes.size} notes", false, "", "", {}, {}, {}, reserveNavigationSpace = true)
            },
            pinned = {
                if (pinnedNotes.isNotEmpty()) CorpusPinnedStrip(
                    items = pinnedNotes.map { CorpusPinnedItem(it.id, it.name, uiState.workspace.parentFolderName(it.id)) },
                    onClick = onOpenNote, onLongPress = {}, modifier = Modifier.padding(bottom = 10.dp),
                )
            },
        )
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .zIndex(if (searchOpen) 1f else 0f)
            .background(colors.bg),
        contentPadding = PaddingValues(
            start = 14.dp,
            top = 4.dp,
            end = 14.dp,
            bottom = 96.dp,
        ),
    ) {
        item(key = "corpus_study_header") {
            CorpusHeader(
                title = corpusTitle,
                metadata = "${allFolders.size} ${if (allFolders.size == 1) "folder" else "folders"} · " +
                    "${allNotes.size} ${if (allNotes.size == 1) "note" else "notes"}",
                searchOpen = searchOpen,
                searchQuery = searchQuery,
                searchPlaceholder = "Search notes and folders...",
                onSearchQueryChange = onSearchQueryChange,
                onSearchOpen = onSearchOpen,
                onSearchClose = onSearchClose,
                reserveNavigationSpace = true,
            )
            uiState.studyOrganisationError?.let { Text(it, color = colors.textSecondary, fontSize = 12.sp) }
            if (organizeMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onDoneOrganizing)
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text("Done", color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.W700)
                }
            }
        }

        if (currentFolderMode == FOLDER_MODE_NOTEBOOK && !searching) {
            item(key = "corpus_notebook_sticky_notes") {
                NotebookStickyNotesSection(
                    notes = uiState.notebookStickyNotes,
                    onNewClick = onNewStickyClick,
                    onViewAllClick = onViewAllStickiesClick,
                    onNoteClick = onStickyClick,
                )
            }
        }

        if (pinnedNotes.isNotEmpty() && !searching) {
            item(key = "corpus_study_pinned") {
                CorpusPinnedStrip(
                    items = pinnedNotes.map { note ->
                        CorpusPinnedItem(note.id, note.name, uiState.workspace.parentFolderName(note.id))
                    },
                    onClick = { id ->
                        val note = allNotes.firstOrNull { it.id == id }
                        if (selectionMode && note != null) onToggleNoteSelection(note) else onOpenNote(id)
                    },
                    onLongPress = { id -> allNotes.firstOrNull { it.id == id }?.let(onMore) },
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
        }

        if (searching && matchingFolders.isEmpty() && matchingNotes.isEmpty()) {
            item(key = "corpus_study_empty") {
                CorpusEmptyState(
                    icon = Icons.Rounded.FolderOpen,
                    title = "No matching notes or folders",
                )
            }
        } else if (searching) {
            item(key = "corpus_study_search_results") {
                Column {
                    val resultLabel = when {
                        matchingFolders.isEmpty() -> "${matchingNotes.size} ${if (matchingNotes.size == 1) "note" else "notes"}"
                        matchingNotes.isEmpty() -> "${matchingFolders.size} ${if (matchingFolders.size == 1) "folder" else "folders"}"
                        else -> "${matchingFolders.size + matchingNotes.size} results"
                    }
                    CorpusSearchSummary(resultLabel = resultLabel, contextLabel = "in $corpusTitle")
                    matchingFolders.forEach { folder ->
                        CorpusFolderRow(
                            title = folder.name,
                            colorKey = folder.colorKey,
                            count = folder.count.takeIf { it > 0 } ?: folder.children.size,
                            expanded = false,
                            onToggle = { onToggleFolder(folder) },
                            onLongPress = { onMore(folder) },
                            onAdd = null,
                        )
                    }
                    matchingNotes.forEach { note ->
                        CorpusLeafRow(
                            title = note.name,
                            icon = Icons.Outlined.Description,
                            onClick = { if (selectionMode) onToggleNoteSelection(note) else onOpenNote(note.id) },
                            onLongPress = { onMore(note) },
                            selected = note.id in selectedItemIds,
                            selectionMode = selectionMode,
                            pinned = note.pinned,
                            attachmentCount = note.attachmentCount,
                            showFullTitle = uiState.showFullNoteTitles,
                        )
                    }
                }
            }
        } else if (displayedWorkspace.isEmpty()) {
            item(key = "corpus_study_empty") {
                CorpusEmptyState(
                    icon = Icons.Rounded.FolderOpen,
                    title = if (corpusTitle == "Study") "No study items yet" else "No $corpusTitle items yet",
                )
            }
        } else {
            item(key = "corpus_study_tree") {
                Column {
                    displayedWorkspace.forEach { item ->
                        StudyCorpusItem(
                            item = item,
                            searching = false,
                            isFolderExpanded = isFolderExpanded,
                            onToggleFolder = onToggleFolder,
                            onCreateInside = onCreateInside,
                            onOpenNote = onOpenNote,
                            onMore = onMore,
                            selectionMode = selectionMode,
                            selectedItemIds = selectedItemIds,
                            onToggleNoteSelection = onToggleNoteSelection,
                            onBeginNoteSelection = onBeginNoteSelection,
                            showFullTitle = uiState.showFullNoteTitles,
                            depth = 0,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyCorpusItem(
    item: VaultTreeItem,
    searching: Boolean,
    isFolderExpanded: (String) -> Boolean,
    onToggleFolder: (VaultTreeItem) -> Unit,
    onCreateInside: (VaultTreeItem) -> Unit,
    onOpenNote: (String) -> Unit,
    onMore: (VaultTreeItem) -> Unit,
    selectionMode: Boolean,
    selectedItemIds: Set<String>,
    onToggleNoteSelection: (VaultTreeItem) -> Unit,
    onBeginNoteSelection: (VaultTreeItem) -> Unit,
    showFullTitle: Boolean,
    depth: Int,
) {
    if (item.type == VaultTreeItemType.Folder) {
        val expanded = searching || isFolderExpanded(item.id)
        CorpusFolderRow(
            title = item.name,
            colorKey = item.colorKey,
            count = item.count.takeIf { it > 0 } ?: item.children.size,
            expanded = expanded,
            onToggle = { onToggleFolder(item) },
            onLongPress = { onMore(item) },
            onAdd = null,
            depth = depth,
        )
        CorpusExpandedChildren(expanded = expanded) {
            item.children.forEach { child ->
                StudyCorpusItem(
                    item = child,
                    searching = searching,
                    isFolderExpanded = isFolderExpanded,
                    onToggleFolder = onToggleFolder,
                    onCreateInside = onCreateInside,
                    onOpenNote = onOpenNote,
                    onMore = onMore,
                    selectionMode = selectionMode,
                    selectedItemIds = selectedItemIds,
                    onToggleNoteSelection = onToggleNoteSelection,
                    onBeginNoteSelection = onBeginNoteSelection,
                    showFullTitle = showFullTitle,
                    depth = depth + 1,
                )
            }
        }
    } else {
        CorpusLeafRow(
            title = item.name,
            icon = Icons.Outlined.Description,
            onClick = { if (selectionMode) onToggleNoteSelection(item) else onOpenNote(item.id) },
            onLongPress = { onMore(item) },
            selected = item.id in selectedItemIds,
            selectionMode = selectionMode,
            pinned = item.pinned,
            attachmentCount = item.attachmentCount,
            showFullTitle = showFullTitle,
            depth = depth,
        )
        if (item.children.isNotEmpty()) {
            Column {
                item.children.forEach { child ->
                    StudyCorpusItem(
                        item = child,
                        searching = searching,
                        isFolderExpanded = isFolderExpanded,
                        onToggleFolder = onToggleFolder,
                        onCreateInside = onCreateInside,
                        onOpenNote = onOpenNote,
                        onMore = onMore,
                        selectionMode = selectionMode,
                        selectedItemIds = selectedItemIds,
                        onToggleNoteSelection = onToggleNoteSelection,
                        onBeginNoteSelection = onBeginNoteSelection,
                        showFullTitle = showFullTitle,
                        depth = depth + 1,
                    )
                }
            }
        }
    }
}



private enum class FolderDialogMode {
    CreateRoot,
    CreateSubfolder,
    Rename,
}

internal data class PremiumAction(
    val label: String,
    val icon: ImageVector,
    val destructive: Boolean = false,
    val section: String? = null,
    val onClick: () -> Unit,
)

private fun AttachmentSample.toEntityOrNull(): AttachmentEntity? =
    if (id.isBlank() || noteId.isBlank() || localPath.isBlank()) {
        null
    } else {
        AttachmentEntity(
            id = id,
            noteId = noteId,
            fileName = name,
            mimeType = mimeType,
            sizeBytes = 0,
            localPath = localPath,
            remoteUrl = null,
            createdAt = 0L,
        )
    }

private enum class WorkspaceSortMode {
    FoldersFirst,
    Name,
    RecentlyEdited,
}

@Composable
private fun SelectionManageBar(
    selectedCount: Int,
    selectedNoteCount: Int,
    showExtendedActions: Boolean,
    onMoveNotes: () -> Unit,
    onPinNotes: () -> Unit,
    onFavouriteNotes: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = VaultThemeTokens.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = VaultSpacing.screen),
        color = colors.elevated,
        shape = VaultShapes.lg,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentBorder),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(VaultSpacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(VaultSpacing.xs)) {
                Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp), tint = colors.accent)
                Text(
                    text = "$selectedCount selected",
                    style = androidx.compose.material3.MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.W700),
                    color = colors.text,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    enabled = selectedNoteCount > 0,
                    onClick = onMoveNotes,
                ) {
                    Text("Move")
                }
                TextButton(onClick = onDone) {
                    Text("X")
                }
            }
            if (showExtendedActions) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(VaultSpacing.xs)) {
                    item {
                        SelectionActionPill("Pin", enabled = selectedNoteCount > 0, onClick = onPinNotes)
                    }
                    item {
                        SelectionActionPill("Favourite", enabled = selectedNoteCount > 0, onClick = onFavouriteNotes)
                    }
                    item {
                        SelectionActionPill("Delete", enabled = selectedCount > 0, destructive = true, onClick = onDelete)
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionActionPill(
    label: String,
    enabled: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = VaultThemeTokens.colors
    Surface(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        shape = VaultShapes.pill,
        color = if (enabled) colors.surface else colors.inset,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            style = androidx.compose.material3.MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W700),
            color = when {
                !enabled -> colors.textMuted
                destructive -> colors.warning
                else -> colors.text
            },
        )
    }
}

@Composable
internal fun PremiumActionDialog(
    title: String,
    actions: List<PremiumAction>,
    onDismiss: () -> Unit,
    showDescriptions: Boolean = true,
) {
    val groups = actions.fold(mutableListOf<CorpusActionGroup>()) { result, action ->
        val mapped = CorpusAction(action.label, action.icon, action.destructive, onClick = action.onClick)
        val last = result.lastOrNull()
        if (last != null && last.label == action.section) {
            result[result.lastIndex] = last.copy(actions = last.actions + mapped)
        } else {
            result += CorpusActionGroup(label = action.section, actions = listOf(mapped))
        }
        result
    }
    CorpusActionSheet(
        title = title,
        onDismiss = onDismiss,
        groups = groups,
        showDescriptions = showDescriptions,
    )
}

private fun VaultTreeItem.flattenFolders(): List<VaultTreeItem> =
    if (type == VaultTreeItemType.Folder) {
        listOf(this) + children.flatMap { it.flattenFolders() }
    } else {
        emptyList()
    }

private fun List<VaultTreeItem>.parentFolderName(itemId: String): String? {
    forEach { folder ->
        if (folder.type == VaultTreeItemType.Folder) {
            if (folder.children.any { it.id == itemId }) return folder.name
            folder.children.parentFolderName(itemId)?.let { return it }
        }
    }
    return null
}

private fun List<VaultTreeItem>.selectedTreeItems(selectedItemIds: Map<String, Boolean>): List<VaultTreeItem> {
    val selected = mutableListOf<VaultTreeItem>()
    forEach { it.collectSelectedItems(selectedItemIds, selected) }
    return selected
}

private fun VaultTreeItem.collectSelectedItems(
    selectedItemIds: Map<String, Boolean>,
    selected: MutableList<VaultTreeItem>,
) {
    if (selectedItemIds[id] == true) selected += this
    children.forEach { it.collectSelectedItems(selectedItemIds, selected) }
}

private fun VaultTreeItem.flattenNotes(): List<VaultTreeItem> =
    if (type == VaultTreeItemType.Note) {
        listOf(this) + children.flatMap { it.flattenNotes() }
    } else {
        children.flatMap { it.flattenNotes() }
    }

private fun List<VaultTreeItem>.filterStudyTree(query: String): List<VaultTreeItem> {
    val term = query.trim()
    if (term.isBlank()) return this
    return mapNotNull { it.filterStudyNode(term) }
}

private fun VaultTreeItem.filterStudyNode(term: String): VaultTreeItem? {
    val matchingChildren = children.mapNotNull { it.filterStudyNode(term) }
    val matches = name.contains(term, ignoreCase = true) ||
        description.orEmpty().contains(term, ignoreCase = true) ||
        preview.contains(term, ignoreCase = true)
    return when {
        matches -> this
        matchingChildren.isNotEmpty() -> copy(children = matchingChildren)
        else -> null
    }
}

private fun VaultTreeItem.containsFolder(folderId: String): Boolean =
    children.any { it.id == folderId || it.containsFolder(folderId) }

internal fun VaultTreeItem.flattenFolderPaths(parentPath: String = ""): List<Pair<String, String>> =
    flattenFolderPathItems(parentPath).map { (folder, path) -> folder.id to path }

private fun VaultTreeItem.flattenFolderPathItems(parentPath: String = ""): List<Pair<VaultTreeItem, String>> =
    if (type == VaultTreeItemType.Folder) {
        val path = if (parentPath.isBlank()) name else "$parentPath / $name"
        listOf(this to path) + children.flatMap { it.flattenFolderPathItems(path) }
    } else {
        emptyList()
}

private fun MutableMap<String, Boolean>.toggle(id: String) {
    if (this[id] == true) remove(id) else this[id] = true
}

private fun List<VaultTreeItem>.sortForMode(mode: WorkspaceSortMode): List<VaultTreeItem> =
    map { it.copy(children = it.children.sortForMode(mode)) }
        .let { items ->
            val normallySorted = when (mode) {
                WorkspaceSortMode.FoldersFirst -> items.sortedBy { it.type != VaultTreeItemType.Folder }
                WorkspaceSortMode.Name -> items.sortedBy { it.name.lowercase() }
                WorkspaceSortMode.RecentlyEdited -> items.sortedByDescending { it.updatedAt }
            }
            normallySorted.partition { item ->
                item.type == VaultTreeItemType.Note && (item.pinned || item.folderPinned)
            }.let { (pinnedNotes, remainingItems) -> pinnedNotes + remainingItems }
        }

private fun List<VaultTreeItem>.toPremiumFolderActions(
    icon: ImageVector,
    destructive: Boolean = false,
    onClick: (VaultTreeItem) -> Unit,
): List<PremiumAction> =
    if (isEmpty()) {
        listOf(PremiumAction("No folders yet", icon) {})
    } else {
        map { folder ->
            PremiumAction(folder.name, icon, destructive = destructive) { onClick(folder) }
        }
    }

private fun List<Pair<VaultTreeItem, String>>.toPremiumFolderPathActions(
    icon: ImageVector,
    destructive: Boolean = false,
    onClick: (VaultTreeItem) -> Unit,
): List<PremiumAction> =
    if (isEmpty()) {
        listOf(PremiumAction("No folders yet", icon) {})
    } else {
        map { (folder, path) ->
            PremiumAction(path, icon, destructive = destructive) { onClick(folder) }
        }
    }

private fun List<VaultTreeItem>.toPremiumNoteActions(
    icon: ImageVector,
    emptyLabel: String,
    onClick: (VaultTreeItem) -> Unit,
): List<PremiumAction> =
    if (isEmpty()) {
        listOf(PremiumAction(emptyLabel, icon) {})
    } else {
        map { note ->
            PremiumAction(note.name, icon) { onClick(note) }
        }
    }
