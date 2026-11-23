package com.myvault.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.myvault.app.data.local.VaultDatabase
import com.myvault.app.data.local.dao.AttachmentDao
import com.myvault.app.data.local.dao.FolderDao
import com.myvault.app.data.local.dao.NoteDao
import com.myvault.app.data.local.dao.PdfAnnotationDao
import com.myvault.app.data.local.entity.AttachmentEntity
import com.myvault.app.data.local.entity.FOLDER_MODE_LIBRARY
import com.myvault.app.data.local.entity.FOLDER_MODE_STUDY
import com.myvault.app.ui.model.AttachmentSample
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AttachmentRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: VaultDatabase,
    private val attachmentDao: AttachmentDao,
    private val folderDao: FolderDao,
    private val noteDao: NoteDao,
    private val pdfAnnotationDao: PdfAnnotationDao,
    private val backupJournal: BackupChangeJournal,
    private val backupBinaries: BackupBinaryStore,
) {
    fun observeCardsForMode(mode: String) = combine(
        attachmentDao.observeAll(),
        noteDao.observeAll(),
        folderDao.observeAll(),
    ) { attachments, notes, folders ->
        val visibleFolderIds = folders.filter { it.mode == mode }.map { it.id }.toSet()
        val visibleNotes = notes.filter { note ->
            note.folderId in visibleFolderIds || (note.folderId == null && mode == FOLDER_MODE_STUDY)
        }
        val visibleNoteIds = visibleNotes.map { it.id }.toSet()
        val noteTitles = visibleNotes.associate { it.id to it.title }
        attachments
            .filter { it.noteId in visibleNoteIds }
            .map {
                AttachmentSample(
                    name = it.fileName,
                    note = noteTitles[it.noteId] ?: "Untitled note",
                    size = it.sizeLabel(),
                    date = it.createdAt.toRelativeTime(),
                    kind = it.kindLabel(),
                    id = it.id,
                    noteId = it.noteId,
                    mimeType = it.mimeType,
                    localPath = it.localPath,
                )
            }
    }

    fun observeAttachment(id: String) = attachmentDao.observeById(id)

    suspend fun getAttachment(id: String): AttachmentEntity? =
        attachmentDao.getByIdIncludingDeleted(id)?.takeIf { it.deletedAt == null }

    fun observeForNote(noteId: String) = attachmentDao.observeForNote(noteId)

    fun observeCountForNote(noteId: String) = attachmentDao.observeCountForNote(noteId)

    fun observeLibraryFiles() = attachmentDao.observeLibraryFiles()

    fun observeForLibraryFolder(folderId: String) = attachmentDao.observeForLibraryFolder(folderId)

    fun observeRootLibraryFiles() = attachmentDao.observeRootLibraryFiles()

    suspend fun displayName(uri: Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.displayName(uri)
    }

    suspend fun findDuplicateLibraryPdf(folderId: String?, uri: Uri): AttachmentEntity? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val fileName = resolver.displayName(uri).sanitizeFileName()
        val mimeType = resolver.getType(uri).orEmpty()
        if (!fileName.isPdfFileName() && mimeType != "application/pdf") return@withContext null
        attachmentDao.findDuplicateLibraryPdf(folderId = folderId, fileName = fileName)
    }

    suspend fun attachDocument(noteId: String, uri: Uri): String = withBinaryWrite {
        val resolver = context.contentResolver
        val id = UUID.randomUUID().toString()
        val fileName = resolver.displayName(uri).sanitizeFileName().ifBlank { "attachment-$id" }
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        val attachmentsDir = File(context.filesDir, "attachments/$noteId").apply { mkdirs() }
        val localFile = File(attachmentsDir, "${id}_$fileName")

        val digest = resolver.openInputStream(uri)?.use { backupBinaries.writeNew(localFile, it) }
            ?: error("Unable to open selected file")

        val sizeBytes = digest.size
        database.withTransaction {
            attachmentDao.upsertAll(
                listOf(
                    AttachmentEntity(
                        id = id,
                        noteId = noteId,
                        fileName = fileName,
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        localPath = localFile.absolutePath,
                        remoteUrl = null,
                        createdAt = System.currentTimeMillis(),
                    ),
                ),
            )
            backupBinaries.persistWritten(attachmentDao.getByIdIncludingDeleted(id)!!, digest)
        }
        id
    }

    suspend fun attachGeneratedImage(
        noteId: String,
        fileName: String,
        bytes: ByteArray,
        sourceUrl: String?,
    ): String = withBinaryWrite {
        val id = UUID.randomUUID().toString()
        val safeName = fileName.sanitizeFileName().ifBlank { "pdf-clip-$id.png" }
        val attachmentsDir = File(context.filesDir, "attachments/$noteId").apply { mkdirs() }
        val localFile = File(attachmentsDir, "${id}_$safeName")
        val digest = bytes.inputStream().use { backupBinaries.writeNew(localFile, it) }
        database.withTransaction {
            attachmentDao.upsertAll(
                listOf(
                    AttachmentEntity(
                        id = id,
                        noteId = noteId,
                        fileName = safeName,
                        mimeType = "image/png",
                        sizeBytes = localFile.length(),
                        localPath = localFile.absolutePath,
                        remoteUrl = sourceUrl,
                        createdAt = System.currentTimeMillis(),
                    ),
                ),
            )
            backupBinaries.persistWritten(attachmentDao.getByIdIncludingDeleted(id)!!, digest)
        }
        id
    }

    suspend fun importLibraryDocument(folderId: String?, uri: Uri): String = withBinaryWrite {
        importLibraryDocumentInternal(folderId, uri)
    }

    internal suspend fun importLibraryDocumentInternal(folderId: String?, uri: Uri): String {
        val resolver = context.contentResolver
        val id = UUID.randomUUID().toString()
        val fileName = sanitizeAttachmentFileName(resolver.displayName(uri)).ifBlank { "library-file-$id" }
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        val attachmentsDir = File(context.filesDir, "library/${folderId ?: "root"}").apply { mkdirs() }
        val localFile = File(attachmentsDir, "${id}_$fileName")

        val digest = resolver.openInputStream(uri)?.use { backupBinaries.writeNew(localFile, it) }
            ?: error("Unable to open selected file")

        val sizeBytes = digest.size
        database.withTransaction {
            attachmentDao.upsertAll(
                listOf(
                    AttachmentEntity(
                        id = id,
                        noteId = "",
                        libraryFolderId = folderId,
                        orderIndex = nextLibraryOrder(folderId),
                        fileName = fileName,
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        localPath = localFile.absolutePath,
                        remoteUrl = null,
                        createdAt = System.currentTimeMillis(),
                    ),
                ),
            )
            backupBinaries.persistWritten(attachmentDao.getByIdIncludingDeleted(id)!!, digest)
        }
        return id
    }

    suspend fun replaceLibraryPdf(existingAttachmentId: String, uri: Uri): String = withBinaryWrite {
        val existing = attachmentDao.getByIdIncludingDeleted(existingAttachmentId)
            ?: error("Original PDF could not be found")
        val resolver = context.contentResolver
        val fileName = sanitizeAttachmentFileName(resolver.displayName(uri)).ifBlank { existing.fileName }
        val mimeType = resolver.getType(uri) ?: existing.mimeType
        check(fileName.isPdfFileName() || mimeType == "application/pdf") { "Only PDFs can be replaced here." }
        val attachmentsDir = File(context.filesDir, "library/${existing.libraryFolderId ?: "root"}").apply { mkdirs() }
        val localFile = File(attachmentsDir, "${existing.id}_${UUID.randomUUID()}_$fileName")

        val digest = resolver.openInputStream(uri)?.use { backupBinaries.writeNew(localFile, it) }
            ?: error("Unable to open selected file")

        val sizeBytes = digest.size
        database.withTransaction {
            attachmentDao.upsertAll(
                listOf(
                    existing.copy(
                        fileName = fileName,
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        localPath = localFile.absolutePath,
                        deletedAt = null,
                        createdAt = System.currentTimeMillis(),
                    ),
                ),
            )
            backupBinaries.persistWritten(attachmentDao.getByIdIncludingDeleted(existing.id)!!, digest)
        }
        runCatching {
            File(existing.localPath).takeIf { it.absolutePath != localFile.absolutePath && it.exists() }?.delete()
        }
        existing.id
    }

    private suspend fun <T> withBinaryWrite(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        backupJournal.binaryMutex.withLock { block() }
    }

    suspend fun exportAttachmentToUri(attachmentId: String, destination: Uri) = withContext(Dispatchers.IO) {
        val attachment = attachmentDao.getByIdIncludingDeleted(attachmentId)
            ?: error("File could not be found in MyVault.")
        check(attachment.deletedAt == null) { "File is no longer available." }
        val source = attachment.exportSource()
        context.contentResolver.openOutputStream(destination)?.use { output ->
            source.inputStream().use { input -> input.copyTo(output) }
        } ?: error("Unable to open the selected save location.")
    }

    suspend fun stageSelectedFiles(ids: List<String>, mode: String): StagedExport = withBinaryWrite {
        val files = database.withTransaction { checkedLibrarySelection(ids, mode) }
        val operation = coroutineContext
        stageSelectionExport(context.cacheDir, "MyVault-Library-Export.zip", files.map { attachment ->
            val source = attachment.exportSource()
            ExportEntry(attachment.fileName, attachment.mimeType.ifBlank { "application/octet-stream" }) { output ->
                operation.ensureActive()
                source.inputStream().use { it.copyTo(output) }
            }
        })
    }

    private fun AttachmentEntity.exportSource(): File {
        val source = File(localPath)
        check(source.isFile) { "A stored file is missing. It may need to be restored from backup." }
        return source
    }

    private suspend fun checkedLibrarySelection(ids: List<String>, mode: String): List<AttachmentEntity> {
        require(ids.isNotEmpty())
        val folders = folderDao.getAll()
        return ids.distinct().map { id ->
            val attachment = attachmentDao.getByIdIncludingDeleted(id)
            check(attachment != null && attachment.deletedAt == null &&
                (attachment.libraryFolderId?.let { folders.isActiveFolderInMode(it, mode) }
                    ?: (mode == FOLDER_MODE_LIBRARY && attachment.noteId.isBlank()))
            ) { "A selected file is no longer available in this Library." }
            attachment
        }
    }

    suspend fun moveSelectedFiles(ids: List<String>, mode: String, folderId: String?) = withContext(Dispatchers.IO) {
        database.withTransaction {
            val files = checkedLibrarySelection(ids, mode)
            check(
                if (folderId == null) {
                    mode == FOLDER_MODE_LIBRARY && files.all { it.noteId.isBlank() }
                } else {
                    folderDao.getAll().isActiveFolderInMode(folderId, mode)
                },
            ) { "Choose an available Library folder. Files attached to notes need a folder." }
            files.forEach { moveLibraryAttachmentInTransaction(it.id, it.libraryFolderId, folderId) }
        }
    }

    suspend fun deleteSelectedFiles(ids: List<String>, mode: String) = withContext(Dispatchers.IO) {
        database.withTransaction {
            val files = checkedLibrarySelection(ids, mode)
            val now = System.currentTimeMillis()
            files.forEach { attachmentDao.updateDeletedAt(it.id, now) }
        }
    }

    suspend fun importLibraryDocuments(folderId: String?, uris: List<Uri>): LibraryImportResult = withBinaryWrite {
        var failedCount = 0
        val importedIds = mutableListOf<String>()
        uris.distinct().forEach { uri ->
            runCatching {
                importLibraryDocumentInternal(folderId, uri)
            }.onSuccess { id ->
                importedIds += id
            }.onFailure {
                failedCount += 1
            }
        }
        LibraryImportResult(importedIds = importedIds, failedCount = failedCount)
    }

    suspend fun repairUnpromotedRestoredAttachments() =
        repairUnpromotedRestoredAttachments(database, context.filesDir)

    suspend fun deleteAttachment(attachmentId: String) = withContext(Dispatchers.IO) {
        attachmentDao.updateDeletedAt(attachmentId, System.currentTimeMillis())
    }

    suspend fun renameAttachment(attachmentId: String, fileName: String) = withContext(Dispatchers.IO) {
        val cleanName = fileName.sanitizeFileName()
        if (cleanName.isNotBlank()) {
            attachmentDao.updateFileName(attachmentId, cleanName)
        }
    }

    suspend fun moveLibraryAttachment(attachmentId: String, folderId: String?) = withContext(Dispatchers.IO) {
        database.withTransaction {
            val oldFolderId = attachmentDao.getByIdIncludingDeleted(attachmentId)?.libraryFolderId
            moveLibraryAttachmentInTransaction(attachmentId, oldFolderId, folderId)
        }
    }

    private suspend fun moveLibraryAttachmentInTransaction(attachmentId: String, oldFolderId: String?, folderId: String?) {
        if (oldFolderId == folderId) return
        val order = nextLibraryOrder(folderId)
        attachmentDao.updateLibraryFolder(attachmentId, folderId)
        attachmentDao.updateManualOrder(attachmentId, order)
        val now = System.currentTimeMillis()
        pdfAnnotationDao.updateSourceFolderForAttachment(attachmentId, folderId, now)
        pdfAnnotationDao.updateDisplayFolderForAttachmentIfMatching(attachmentId, oldFolderId, folderId, now)
    }

    suspend fun setPinned(attachmentId: String, pinned: Boolean) = withContext(Dispatchers.IO) {
        attachmentDao.updatePinned(attachmentId, pinned)
    }

    private suspend fun nextLibraryOrder(parent: String?): Int = maxOf(
        folderDao.getAll().filter { it.parentId == parent && (it.mode == "library" || it.mode == "personal_library") }.maxOfOrNull { it.orderIndex } ?: -1,
        attachmentDao.getAll().filter { it.libraryFolderId == parent && (it.noteId.isBlank() || it.libraryFolderId != null) }.mapNotNull { it.orderIndex }.maxOrNull() ?: -1,
    ) + 1
}

data class LibraryImportResult(
    val importedIds: List<String>,
    val failedCount: Int,
)

private fun android.content.ContentResolver.displayName(uri: Uri): String =
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index).orEmpty() else ""
    }.orEmpty()

private fun android.content.ContentResolver.fileSize(uri: Uri): Long =
    query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (index >= 0 && cursor.moveToFirst()) cursor.getLong(index) else 0L
    } ?: 0L

internal fun sanitizeAttachmentFileName(name: String): String =
    name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()

private fun String.sanitizeFileName(): String =
    sanitizeAttachmentFileName(this)

private fun String.isPdfFileName(): Boolean =
    endsWith(".pdf", ignoreCase = true)

internal suspend fun repairUnpromotedRestoredAttachments(
    database: VaultDatabase,
    filesDir: File,
) = withContext(Dispatchers.IO) {
    val unpromoted = database.attachmentDao().getAllIncludingDeleted().filter {
        it.localPath.contains("backup-graph-restores") || it.localPath.endsWith(".verified")
    }
    if (unpromoted.isEmpty()) return@withContext

    database.withTransaction {
        // Suppress journal triggers without altering originEpoch or ticking generation
        database.openHelper.writableDatabase.execSQL("UPDATE backup_journal_state SET suppressionDepth = suppressionDepth + 1 WHERE id = 1")
        try {
            unpromoted.forEach { attachment ->
                val currentFile = File(attachment.localPath)
                val targetDir = if (!attachment.noteId.isNullOrBlank()) {
                    File(filesDir, "attachments/${attachment.noteId}").apply { mkdirs() }
                } else {
                    File(filesDir, "library/${attachment.libraryFolderId.takeUnless { it.isNullOrBlank() } ?: "root"}").apply { mkdirs() }
                }
                val cleanName = sanitizeAttachmentFileName(attachment.fileName).ifBlank { "attachment-${attachment.id}" }
                val targetFile = File(targetDir, "${attachment.id}_$cleanName")

                if (currentFile.exists() && currentFile.canonicalPath != targetFile.canonicalPath) {
                    if (!currentFile.renameTo(targetFile)) {
                        val temp = File(targetDir, "${targetFile.name}.tmp")
                        currentFile.inputStream().use { input ->
                            temp.outputStream().use { output -> input.copyTo(output) }
                        }
                        if (temp.renameTo(targetFile)) {
                            currentFile.delete()
                        }
                    }
                }

                if (targetFile.exists()) {
                    val canonicalPath = targetFile.canonicalPath
                    database.openHelper.writableDatabase.execSQL(
                        "UPDATE attachments SET localPath = ? WHERE id = ?",
                        arrayOf(canonicalPath, attachment.id)
                    )
                    database.openHelper.writableDatabase.execSQL(
                        "UPDATE backup_binary_fingerprints SET localPath = ?, status = 'VERIFIED' WHERE attachmentId = ?",
                        arrayOf(canonicalPath, attachment.id)
                    )
                }
            }
        } finally {
            database.openHelper.writableDatabase.execSQL("UPDATE backup_journal_state SET suppressionDepth = suppressionDepth - 1 WHERE id = 1")
        }
    }
}
