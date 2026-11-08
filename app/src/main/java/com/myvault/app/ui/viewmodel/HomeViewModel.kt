package com.myvault.app.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myvault.app.data.local.DatabaseSeeder
import com.myvault.app.data.repository.AttachmentRepository
import com.myvault.app.data.repository.FolderRepository
import com.myvault.app.data.repository.FolderStickyNoteRepository
import com.myvault.app.data.repository.NotebookStickyNoteRepository
import com.myvault.app.data.repository.HomeSnapshotRepository
import com.myvault.app.data.repository.DashboardActivityRepository
import com.myvault.app.ui.model.StudyOrganisationState
import com.myvault.app.ui.model.StudySortMode
import com.myvault.app.ui.model.studySiblings
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException
import com.myvault.app.data.repository.NoteRepository
import com.myvault.app.data.repository.SearchRepository
import com.myvault.app.data.preferences.VaultPreferences
import com.myvault.app.data.quran.QuranReflectionRepository
import com.myvault.app.data.quran.QuranCatalogRepository
import com.myvault.app.data.quran.QuranReflectionItem
import com.myvault.app.data.quran.QuranReflectionSummary
import com.myvault.app.data.quran.QURAN_REFLECTION_FOLDER_NAME
import com.myvault.app.data.local.entity.FolderEntity
import com.myvault.app.data.local.entity.NotebookStickyNoteEntity
import com.myvault.app.data.local.entity.FOLDER_MODE_NOTEBOOK
import com.myvault.app.data.local.entity.FOLDER_MODE_PERSONAL
import com.myvault.app.data.local.entity.FOLDER_MODE_STUDY
import com.myvault.app.data.local.entity.NOTEBOOK_ROOT_FOLDER_NAME
import com.myvault.app.ui.components.SearchResultData
import com.myvault.app.ui.components.VaultNoteCardData
import com.myvault.app.ui.components.VaultTreeItem
import com.myvault.app.ui.components.VaultTreeItemType
import com.myvault.app.ui.model.AttachmentSample
import com.myvault.app.ui.screens.parseRichImport
import com.myvault.app.ui.screens.toJsonArrayString
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val pinnedNotes: List<VaultNoteCardData> = emptyList(),
    val attachments: List<AttachmentSample> = emptyList(),
    val workspace: List<VaultTreeItem> = emptyList(),
    val searchQuery: String = "",
    val searchNotes: List<SearchResultData> = emptyList(),
    val searchFolders: List<FolderEntity> = emptyList(),
    val searchAttachments: List<AttachmentSample> = emptyList(),
    val searchTags: List<String> = emptyList(),
    val expandedFolderIds: Set<String> = emptySet(),
    val notePreviewLines: Int = 0,
    val showFullNoteTitles: Boolean = false,
    val pinnedExpanded: Boolean = false,
    val quranReflectionSummary: QuranReflectionSummary = QuranReflectionSummary(),
    val quranReflectionItems: List<QuranReflectionItem> = emptyList(),
    val quranContinue: HomeQuranContinue? = null,
    val studyOrganisation: StudyOrganisationState = StudyOrganisationState(),
    val studyOrganisationError: String? = null,
    val notebookStickyNotes: List<NotebookStickyNoteEntity> = emptyList(),
)

data class HomeQuranContinue(
    val surahName: String,
    val surahNumber: Int,
    val ayahNumber: Int,
) {
    val verseKey: String get() = "$surahNumber:$ayahNumber"
}

private val EmptySearchResults = Triple(
    emptyList<SearchResultData>(),
    emptyList<FolderEntity>(),
    emptyList<String>(),
)

@OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    seeder: DatabaseSeeder,
    private val folderRepository: FolderRepository,
    private val stickyNoteRepository: FolderStickyNoteRepository,
    private val notebookStickyNoteRepository: NotebookStickyNoteRepository,
    private val noteRepository: NoteRepository,
    private val attachmentRepository: AttachmentRepository,
    private val searchRepository: SearchRepository,
    private val vaultPreferences: VaultPreferences,
    private val quranReflectionRepository: QuranReflectionRepository,
    private val quranCatalogRepository: QuranCatalogRepository,
    private val homeSnapshotRepository: HomeSnapshotRepository,
    private val dashboardActivityRepository: DashboardActivityRepository,
) : ViewModel() {
    private val searchQuery = MutableStateFlow("")
    private val studyOrganisationError = MutableStateFlow<String?>(null)
    private val debouncedSearchQuery = searchQuery
        .debounce(300)
        .distinctUntilChanged()

    private val searchResults = debouncedSearchQuery.flatMapLatest { query ->
        if (query.isBlank()) {
            flowOf(EmptySearchResults)
        } else {
            combine(
                searchRepository.searchNotes(query),
                searchRepository.searchFolders(query),
                searchRepository.searchTags(query),
            ) { notes, folders, tags ->
                Triple(notes, folders, tags)
            }
        }
    }

    private fun homeContentForMode(mode: String) = combine(
        noteRepository.observePinnedCards(mode),
        attachmentRepository.observeCardsForMode(mode),
        folderRepository.observeWorkspaceTree(mode),
    ) { pinned, attachments, tree ->
        HomeContent(
            pinnedNotes = pinned,
            attachments = attachments,
            tree = if (mode == FOLDER_MODE_STUDY) tree.withoutQuranReflectionFolder() else tree,
        )
    }

    private val quranReflectionHomeState = combine(
        quranReflectionRepository.observeReflectionSummary(),
        quranReflectionRepository.observeReflectionItems(),
    ) { summary, items -> summary to items }

    val uiState: StateFlow<HomeUiState> = combine(
        homeContentForMode(FOLDER_MODE_STUDY),
        searchQuery,
        searchResults,
        vaultPreferences.userPreferences,
        quranReflectionHomeState,
    ) { content, query, results, preferences, quranReflectionHomeState ->
        val (quranReflectionSummary, quranReflectionItems) = quranReflectionHomeState
        val surahNumber = preferences.quranLastReadSurah.coerceIn(1, 114)
        val quranContinue = HomeQuranContinue(
            surahName = quranCatalogRepository.surah(surahNumber)?.name ?: "Surah $surahNumber",
            surahNumber = surahNumber,
            ayahNumber = preferences.quranLastReadAyah.coerceAtLeast(1),
        )
        content.toUiState(
            query = query,
            results = results,
            expandedFolderIds = preferences.expandedFolderIds,
            notePreviewLines = preferences.notePreview.toPreviewLines(),
            showFullNoteTitles = preferences.showFullNoteTitles,
            pinnedExpanded = preferences.pinnedExpandedByMode[FOLDER_MODE_STUDY] ?: false,
            quranReflectionSummary = quranReflectionSummary,
            quranReflectionItems = quranReflectionItems,
            quranContinue = quranContinue,
        )
    }
        .combine(dashboardActivityRepository.studyOrganisation) { state, organisation -> state.copy(studyOrganisation = organisation) }
        .combine(studyOrganisationError) { state, error -> state.copy(studyOrganisationError = error) }
        .onEach { state -> homeSnapshotRepository.save(FOLDER_MODE_STUDY, state) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            homeSnapshotRepository.load(FOLDER_MODE_STUDY) ?: HomeUiState(),
        )

    val personalUiState: StateFlow<HomeUiState> = combine(
        homeContentForMode(FOLDER_MODE_PERSONAL),
        searchQuery,
        searchResults,
        vaultPreferences.userPreferences,
    ) { content, query, results, preferences ->
        content.toUiState(
            query = query,
            results = results,
            expandedFolderIds = preferences.expandedFolderIds,
            notePreviewLines = preferences.notePreview.toPreviewLines(),
            showFullNoteTitles = preferences.showFullNoteTitles,
            pinnedExpanded = preferences.pinnedExpandedByMode[FOLDER_MODE_PERSONAL] ?: false,
            quranReflectionSummary = QuranReflectionSummary(),
            quranReflectionItems = emptyList(),
            quranContinue = null,
        )
    }
        .onEach { state -> homeSnapshotRepository.save(FOLDER_MODE_PERSONAL, state) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            homeSnapshotRepository.load(FOLDER_MODE_PERSONAL) ?: HomeUiState(),
        )

    val notebookUiState: StateFlow<HomeUiState> = combine(
        homeContentForMode(FOLDER_MODE_NOTEBOOK),
        notebookStickyNoteRepository.observeAll(),
        searchQuery,
        searchResults,
        vaultPreferences.userPreferences,
    ) { content, stickies, query, results, preferences ->
        content.toUiState(
            query = query,
            results = results,
            expandedFolderIds = preferences.expandedFolderIds,
            notePreviewLines = preferences.notePreview.toPreviewLines(),
            showFullNoteTitles = preferences.showFullNoteTitles,
            pinnedExpanded = preferences.pinnedExpandedByMode[FOLDER_MODE_NOTEBOOK] ?: false,
            quranReflectionSummary = QuranReflectionSummary(),
            quranReflectionItems = emptyList(),
            quranContinue = null,
        ).copy(notebookStickyNotes = stickies)
    }
        .combine(dashboardActivityRepository.studyOrganisation) { state, organisation -> state.copy(studyOrganisation = organisation) }
        .combine(studyOrganisationError) { state, error -> state.copy(studyOrganisationError = error) }
        .onEach { state -> homeSnapshotRepository.save(FOLDER_MODE_NOTEBOOK, state) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            homeSnapshotRepository.load(FOLDER_MODE_NOTEBOOK) ?: HomeUiState(),
        )

    init {
        viewModelScope.launch { seeder.seedIfNeeded() }
    }

    fun createNote(folderId: String? = null, mode: String = FOLDER_MODE_STUDY, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val targetFolderId = folderId ?: when (mode) {
                FOLDER_MODE_PERSONAL -> folderRepository.ensureRootFolderForMode(name = "Inbox", mode = FOLDER_MODE_PERSONAL)
                FOLDER_MODE_NOTEBOOK -> folderRepository.ensureRootFolderForMode(name = NOTEBOOK_ROOT_FOLDER_NAME, mode = FOLDER_MODE_NOTEBOOK)
                else -> null
            }
            onCreated(noteRepository.createNote(folderId = targetFolderId))
        }
    }

    fun importDocument(uri: Uri, mode: String = FOLDER_MODE_STUDY, onImported: (String) -> Unit) {
        viewModelScope.launch {
            val fileName = attachmentRepository.displayName(uri).ifBlank { "Imported file" }
            val targetFolderId = when (mode) {
                FOLDER_MODE_PERSONAL -> folderRepository.ensureRootFolderForMode(name = "Inbox", mode = FOLDER_MODE_PERSONAL)
                FOLDER_MODE_NOTEBOOK -> folderRepository.ensureRootFolderForMode(name = NOTEBOOK_ROOT_FOLDER_NAME, mode = FOLDER_MODE_NOTEBOOK)
                else -> null
            }
            val noteId = noteRepository.createNote(folderId = targetFolderId, title = fileName.substringBeforeLast('.'))
            attachmentRepository.attachDocument(noteId, uri)
            val imported = parseRichImport(html = null, plainText = "Imported file: $fileName")
            noteRepository.saveRichText(
                noteId = noteId,
                text = imported.document.text,
                styleMarksJson = imported.document.styleMarks.toJsonArrayString(),
            )
            onImported(noteId)
        }
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun createFolder(
        parentId: String? = null,
        name: String,
        mode: String = FOLDER_MODE_STUDY,
        description: String? = null,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            onCreated(folderRepository.createFolder(parentId = parentId, name = name, mode = mode, description = description))
        }
    }

    fun updateFolderDetails(folderId: String, name: String, description: String?) {
        viewModelScope.launch { folderRepository.updateFolderDetails(folderId, name, description) }
    }

    fun updateFolderColor(folderId: String, colorKey: String?) {
        viewModelScope.launch { folderRepository.updateFolderColor(folderId, colorKey) }
    }

    fun moveFolder(folderId: String, parentId: String?) {
        viewModelScope.launch { folderRepository.moveFolder(folderId, parentId) }
    }

    fun moveFolderInOrder(folderId: String, direction: Int) {
        viewModelScope.launch { folderRepository.moveFolderWithinSiblings(folderId, direction) }
    }

    suspend fun reorderStudySiblings(ids: List<String>): Boolean = try {
        folderRepository.reorderStudySiblings(ids)
        withTimeoutOrNull(5_000) {
            uiState.first { state ->
                state.workspace.studySiblings(ids.first()).orEmpty().filter { it.id in ids }
                    .sortedBy { it.orderIndex }.map { it.id } == ids
            }
        }
        true
    } catch (cancelled: CancellationException) { throw cancelled }
      catch (_: Exception) { false }

    fun setStudySortMode(mode: StudySortMode) {
        viewModelScope.launch {
            studyOrganisationError.value = null
            try { dashboardActivityRepository.setStudySortMode(mode) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { studyOrganisationError.value = "Sort preference could not be saved. Please try again." }
        }
    }

    fun moveFolderToMode(folderId: String, mode: String) {
        viewModelScope.launch { folderRepository.moveFolderToMode(folderId, mode) }
    }

    fun setPinnedExpanded(mode: String, expanded: Boolean) {
        viewModelScope.launch { vaultPreferences.setPinnedExpanded(mode, expanded) }
    }

    fun setFolderExpanded(folderId: String, expanded: Boolean) {
        viewModelScope.launch {
            if (expanded && folderId.startsWith("home:study:")) {
                dashboardActivityRepository.recordStudyFolderOpened(folderId.removePrefix("home:study:"))
            }
            val folderIds = vaultPreferences.userPreferences.first().expandedFolderIds.toMutableSet()
            if (expanded) {
                folderIds += folderId
            } else {
                folderIds -= folderId
            }
            vaultPreferences.setExpandedFolderIds(folderIds)
        }
    }

    fun revealFolderPath(mode: String, folderIds: List<String>) {
        if (folderIds.isEmpty()) return
        viewModelScope.launch {
            val expandedIds = vaultPreferences.userPreferences.first().expandedFolderIds.toMutableSet()
            folderIds.forEach { folderId -> expandedIds += "home:$mode:$folderId" }
            vaultPreferences.setExpandedFolderIds(expandedIds)
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch { folderRepository.deleteFolderTree(folderId) }
    }

    fun renameNote(noteId: String, title: String) {
        viewModelScope.launch { noteRepository.updateTitle(noteId, title) }
    }

    fun createSubNote(parentNoteId: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val parent = noteRepository.getNote(parentNoteId) ?: return@launch
            onCreated(
                noteRepository.createNote(
                    folderId = parent.folderId,
                    title = "Untitled sub-note",
                    parentNoteId = parent.id,
                ),
            )
        }
    }

    fun moveNote(noteId: String, folderId: String?, mode: String = FOLDER_MODE_STUDY) {
        viewModelScope.launch {
            val targetFolderId = if (folderId == null && mode == FOLDER_MODE_NOTEBOOK) {
                folderRepository.ensureRootFolderForMode(name = NOTEBOOK_ROOT_FOLDER_NAME, mode = FOLDER_MODE_NOTEBOOK)
            } else {
                folderId
            }
            noteRepository.moveNote(noteId, targetFolderId)
        }
    }

    fun moveNoteToMode(noteId: String, mode: String) {
        viewModelScope.launch { noteRepository.moveNoteToMode(noteId, mode) }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch { noteRepository.deleteNote(noteId) }
    }

    fun setNotePinned(noteId: String, pinned: Boolean) {
        viewModelScope.launch { noteRepository.setPinned(noteId, pinned) }
    }

    fun setNoteFolderPinned(noteId: String, pinned: Boolean) {
        viewModelScope.launch { noteRepository.setFolderPinned(noteId, pinned) }
    }

    fun setNoteFavourite(noteId: String, favourite: Boolean) {
        viewModelScope.launch { noteRepository.setFavourite(noteId, favourite) }
    }

    fun createStickyNote(folderId: String, text: String) {
        viewModelScope.launch { stickyNoteRepository.create(folderId, text) }
    }

    fun createNotebookStickyNote(
        text: String,
        colorPreset: String = "yellow",
        isProminent: Boolean = false,
    ) {
        viewModelScope.launch {
            notebookStickyNoteRepository.create(text, colorPreset, isProminent)
        }
    }

    fun updateNotebookStickyNote(
        id: String,
        text: String,
        colorPreset: String,
        isProminent: Boolean,
    ) {
        viewModelScope.launch {
            notebookStickyNoteRepository.update(id, text, colorPreset, isProminent)
        }
    }

    fun deleteNotebookStickyNote(id: String) {
        viewModelScope.launch {
            notebookStickyNoteRepository.delete(id)
        }
    }

    fun toggleNotebookStickyNoteProminence(id: String) {
        viewModelScope.launch {
            notebookStickyNoteRepository.toggleProminence(id)
        }
    }

    fun moveNotebookStickyNote(id: String, delta: Int) {
        viewModelScope.launch {
            notebookStickyNoteRepository.moveItem(id, delta)
        }
    }
}

private data class HomeContent(
    val pinnedNotes: List<VaultNoteCardData>,
    val attachments: List<AttachmentSample>,
    val tree: List<VaultTreeItem>,
)

private fun List<VaultTreeItem>.withoutQuranReflectionFolder(): List<VaultTreeItem> =
    filterNot { item ->
        item.type == VaultTreeItemType.Folder &&
            item.name.equals(QURAN_REFLECTION_FOLDER_NAME, ignoreCase = true)
    }.map { item -> item.copy(children = item.children.withoutQuranReflectionFolder()) }

private fun String.firstTitleLine(): String {
    val line = lines()
        .firstOrNull { it.isNotBlank() }
        ?.replace(Regex("[#*_`>\\-]+"), "")
        ?.trim()
        .orEmpty()
    return line.ifBlank { "Untitled note" }.take(56)
}

private fun HomeContent.toUiState(
    query: String,
    results: Triple<List<SearchResultData>, List<FolderEntity>, List<String>>,
    expandedFolderIds: Set<String>,
    notePreviewLines: Int,
    showFullNoteTitles: Boolean,
    pinnedExpanded: Boolean,
    quranReflectionSummary: QuranReflectionSummary,
    quranReflectionItems: List<QuranReflectionItem>,
    quranContinue: HomeQuranContinue?,
): HomeUiState {
    val visibleIds = tree.visibleTreeIds()
    return HomeUiState(
        pinnedNotes = pinnedNotes.filter { it.id in visibleIds.noteIds },
        attachments = attachments,
        workspace = tree,
        searchQuery = query,
        searchNotes = results.first.filter { it.id in visibleIds.noteIds },
        searchFolders = results.second.filter { it.id in visibleIds.folderIds },
        searchAttachments = attachments.filter {
            query.isNotBlank() &&
                (it.name.contains(query, ignoreCase = true) || it.note.contains(query, ignoreCase = true))
        }.take(5),
        searchTags = results.third,
        expandedFolderIds = expandedFolderIds,
        notePreviewLines = notePreviewLines,
        showFullNoteTitles = showFullNoteTitles,
        pinnedExpanded = pinnedExpanded,
        quranReflectionSummary = quranReflectionSummary,
        quranReflectionItems = quranReflectionItems.take(8),
        quranContinue = quranContinue,
    )
}

private data class VisibleTreeIds(
    val noteIds: Set<String>,
    val folderIds: Set<String>,
)

private fun List<VaultTreeItem>.visibleTreeIds(): VisibleTreeIds {
    val noteIds = LinkedHashSet<String>()
    val folderIds = LinkedHashSet<String>()
    forEach { item -> item.collectVisibleIds(noteIds, folderIds) }
    return VisibleTreeIds(noteIds = noteIds, folderIds = folderIds)
}

private fun VaultTreeItem.collectVisibleIds(noteIds: MutableSet<String>, folderIds: MutableSet<String>) {
    when (type) {
        VaultTreeItemType.Note -> noteIds += id
        VaultTreeItemType.Folder -> folderIds += id
    }
    children.forEach { it.collectVisibleIds(noteIds, folderIds) }
}

private fun String.toPreviewLines(): Int = when (this) {
    "one" -> 1
    "two" -> 2
    else -> 0
}
