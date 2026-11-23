package com.myvault.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.myvault.app.data.local.entity.FOLDER_MODE_PERSONAL_LIBRARY
import com.myvault.app.data.local.entity.PERSONAL_LIBRARY_ROOT_FOLDER_NAME
import com.myvault.app.data.repository.AttachmentRepository
import com.myvault.app.data.repository.FolderRepository
import com.myvault.app.data.repository.NoteExportFormat
import com.myvault.app.data.repository.NoteExportRepository
import com.myvault.app.data.repository.NoteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class BulkManagementViewModel @Inject constructor(
    private val notes: NoteRepository,
    private val noteExports: NoteExportRepository,
    private val files: AttachmentRepository,
    private val folders: FolderRepository,
) : ViewModel() {
    suspend fun moveNotes(ids: List<String>, mode: String, folderId: String?) =
        notes.moveSelectedNotes(ids, mode, folderId)

    suspend fun deleteNotes(ids: List<String>, mode: String) = notes.deleteSelectedNotes(ids, mode)

    suspend fun exportNotes(ids: List<String>, mode: String, format: NoteExportFormat) =
        noteExports.stageSelectedNotes(ids, mode, format)

    suspend fun moveFiles(ids: List<String>, mode: String, folderId: String?) {
        val target = if (folderId == null && mode == FOLDER_MODE_PERSONAL_LIBRARY) {
            folders.ensureRootFolderForMode(PERSONAL_LIBRARY_ROOT_FOLDER_NAME, mode)
        } else folderId
        files.moveSelectedFiles(ids, mode, target)
    }

    suspend fun deleteFiles(ids: List<String>, mode: String) = files.deleteSelectedFiles(ids, mode)

    suspend fun exportFiles(ids: List<String>, mode: String) = files.stageSelectedFiles(ids, mode)
}
