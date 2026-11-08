package com.myvault.app.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.myvault.app.data.local.VaultDatabase
import com.myvault.app.data.local.dao.AttachmentDao
import com.myvault.app.data.local.dao.BlockDao
import com.myvault.app.data.local.dao.CourseDao
import com.myvault.app.data.local.dao.FolderDao
import com.myvault.app.data.local.dao.FolderStickyNoteDao
import com.myvault.app.data.local.dao.NotebookStickyNoteDao
import com.myvault.app.data.local.dao.KnowledgeTagDao
import com.myvault.app.data.local.dao.NoteDao
import com.myvault.app.data.local.dao.NoteTableDao
import com.myvault.app.data.local.dao.NoteVersionDao
import com.myvault.app.data.local.dao.PdfAnnotationDao
import com.myvault.app.data.local.dao.PdfAnnotationSegmentDao
import com.myvault.app.data.local.dao.PdfReadingProgressDao
import com.myvault.app.data.local.dao.SearchDao
import com.myvault.app.data.local.dao.SourceBacklinkDao
import com.myvault.app.data.local.dao.TagDao
import com.myvault.app.data.local.entity.AttachmentEntity
import com.myvault.app.data.local.optionalLibraryOrder
import com.myvault.app.data.local.withSeededLibraryOrder
import com.myvault.app.data.local.entity.BlockEntity
import com.myvault.app.data.local.entity.CourseConceptCardEntity
import com.myvault.app.data.local.entity.CourseEntity
import com.myvault.app.data.local.entity.CourseFolderEntity
import com.myvault.app.data.local.entity.CourseNoteEntity
import com.myvault.app.data.local.entity.CourseStickyNoteEntity
import com.myvault.app.data.local.entity.FolderEntity
import com.myvault.app.data.local.entity.normalizeFolderColorKey
import com.myvault.app.data.local.entity.FolderStickyNoteEntity
import com.myvault.app.data.local.entity.NotebookStickyNoteEntity
import com.myvault.app.data.local.entity.KnowledgeTagEntity
import com.myvault.app.data.local.entity.KnowledgeTagLinkEntity
import com.myvault.app.data.local.entity.NoteEntity
import com.myvault.app.data.local.entity.NoteTableEntity
import com.myvault.app.data.local.entity.NoteVersionEntity
import com.myvault.app.data.local.entity.NoteTagCrossRef
import com.myvault.app.data.local.entity.PdfAnnotationEntity
import com.myvault.app.data.local.entity.PdfAnnotationSegmentEntity
import com.myvault.app.data.local.entity.isCompatibilityPreservedPdfTextBox
import com.myvault.app.data.local.entity.isValidPdfAnnotationSegment
import com.myvault.app.data.local.entity.PdfReadingProgressEntity
import com.myvault.app.data.local.entity.SourceBacklinkEntity
import com.myvault.app.data.local.entity.TagEntity
import com.myvault.app.data.preferences.VaultBackupPreferences
import com.myvault.app.data.preferences.VaultPreferences
import com.myvault.app.data.preferences.VaultUserPreferences
import com.myvault.app.data.quran.QuranRecentLocation
import com.myvault.app.data.quran.QuranTranslationSource
import com.myvault.app.data.quran.memorization.MemorizationRecord
import com.myvault.app.data.quran.memorization.QuranMemorizationSavedAttempt
import com.myvault.app.data.quran.memorization.QuranSurahMemorizationSavedAttempt
import com.myvault.app.data.quran.memorization.toAttemptPreferenceEntry
import com.myvault.app.data.quran.memorization.toQuranMemorizationSavedAttemptOrNull
import com.myvault.app.data.quran.memorization.toQuranSurahMemorizationSavedAttemptOrNull
import com.myvault.app.data.quran.memorization.toSurahAttemptPreferenceEntry
import com.myvault.app.data.quran.quranCatalog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

internal fun <T> changedRestoreRows(incoming: List<T>, current: List<T>, id: (T) -> String): List<T> {
    val effectiveRows = current.associateBy(id).toMutableMap()
    return incoming.filter { row ->
        val key = id(row)
        if (effectiveRows[key] == row) false else {
            effectiveRows[key] = row
            true
        }
    }
}

@Singleton
class BackupRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: VaultDatabase,
    private val folderDao: FolderDao,
    private val folderStickyNoteDao: FolderStickyNoteDao,
    private val notebookStickyNoteDao: NotebookStickyNoteDao,
    private val noteDao: NoteDao,
    private val blockDao: BlockDao,
    private val courseDao: CourseDao,
    private val tagDao: TagDao,
    private val attachmentDao: AttachmentDao,
    private val searchDao: SearchDao,
    private val noteTableDao: NoteTableDao,
    private val noteVersionDao: NoteVersionDao,
    private val pdfReadingProgressDao: PdfReadingProgressDao,
    private val pdfAnnotationDao: PdfAnnotationDao,
    private val pdfAnnotationSegmentDao: PdfAnnotationSegmentDao,
    private val sourceBacklinkDao: SourceBacklinkDao,
    private val knowledgeTagDao: KnowledgeTagDao,
    private val vaultPreferences: VaultPreferences,
    private val dashboardActivityRepository: DashboardActivityRepository? = null,
) {
    private val backupBinaries by lazy { BackupBinaryStore(context, database, vaultPreferences.backupJournal) }
    suspend fun exportBackup(destination: Uri): BackupResult = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "vault-manual-export-${System.currentTimeMillis()}.vaultbackup")
        try {
            val result = exportBackupToFile(file)
            context.contentResolver.openOutputStream(destination)?.use { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            } ?: error("Unable to create backup file")
            result
        } finally {
            file.delete()
        }
    }

    suspend fun exportBackupToFile(destination: File): BackupResult = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "vault-export-${System.currentTimeMillis()}.vaultbackup")
        try {
            val result = temp.outputStream().use { output -> writeBackup(output) }
            val verification = verifyBackupFile(temp, result)
            check(verification.valid) { verification.message }
            destination.parentFile?.mkdirs()
            temp.copyTo(destination, overwrite = true)
            result
        } finally {
            temp.delete()
        }
    }

    suspend fun exportMetadataForDriveSync(destinationDir: File): BackupResult = withContext(Dispatchers.IO) {
        destinationDir.mkdirs()
        val snapshot = database.withTransaction { buildBackupSnapshot() }
        snapshot.writeMetadataFiles(destinationDir)
        BackupResult(
            folderCount = snapshot.folders.size,
            noteCount = snapshot.notes.size,
            attachmentCount = snapshot.attachments.size,
        )
    }

    suspend fun restoreBackup(source: Uri): BackupResult = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(source)?.use { input ->
            restoreBackup(input)
        } ?: error("Unable to open backup file")
    }

    suspend fun restoreBackupFromFile(source: File): BackupResult = withContext(Dispatchers.IO) {
        source.inputStream().use { input -> restoreBackup(input) }
    }

    private suspend fun writeBackup(output: OutputStream): BackupResult {
        val snapshot = buildBackupSnapshot()
        ZipOutputStream(output.buffered()).use { zip ->
            snapshot.writeMetadataToZip(zip)

            snapshot.attachments.forEach { attachment ->
                val file = File(attachment.localPath)
                if (file.exists() && file.isFile) {
                    zip.putNextEntry(ZipEntry(attachment.backupFileEntry()))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }

        return BackupResult(
            folderCount = snapshot.folders.size,
            noteCount = snapshot.notes.size,
            attachmentCount = snapshot.attachments.size,
        )
    }

    private suspend fun buildBackupSnapshot(): BackupSnapshot {
        val folders = folderDao.getAllIncludingDeleted()
        val folderIds = folders.map { it.id }.toSet()
        val folderStickyNotes = folderStickyNoteDao.getAll().filter { it.folderId in folderIds }
        val notes = NoteRelationshipGraph.sanitizedForAvailableFolders(
            notes = noteDao.getAllIncludingDeleted(),
            availableFolderIds = folderIds,
        )
        val backupNoteIds = notes.map { it.id }.toSet()
        val blocks = blockDao.getAll().filter { it.noteId in backupNoteIds }
        val tags = tagDao.getAll()
        val tagRefs = tagDao.getAllRefs().filter { it.noteId in backupNoteIds }
        val tables = noteTableDao.getAll().filter { it.noteId in backupNoteIds }
        val noteVersions = noteVersionDao.getAll().filter { it.noteId in backupNoteIds }
        val attachments = attachmentDao.getAllIncludingDeleted().filter {
            it.noteId in backupNoteIds || it.noteId.isBlank() || it.libraryFolderId in folderIds
        }
        val backupAttachmentIds = attachments.map { it.id }.toSet()
        val pdfReadingProgress = pdfReadingProgressDao.getAll().filter { it.attachmentId in backupAttachmentIds }
        val pdfAnnotations = pdfAnnotationDao.getAll().filter { it.attachmentId in backupAttachmentIds }
        val backupAnnotationIds = pdfAnnotations.map { it.id }.toSet()
        val pdfAnnotationSegments = pdfAnnotationSegmentDao.getAll().filter {
            it.annotationId in backupAnnotationIds && it.isValidPdfAnnotationSegment()
        }
        val sourceBacklinks = sourceBacklinkDao.getAll().filter {
            it.noteId in backupNoteIds &&
                it.attachmentId in backupAttachmentIds &&
                (it.annotationId == null || it.annotationId in backupAnnotationIds)
        }
        val knowledgeTags = knowledgeTagDao.getAllTags()
        val knowledgeTagIds = knowledgeTags.map { it.id }.toSet()
        val knowledgeTagLinks = knowledgeTagDao.getAllLinks().filter { link ->
            link.tagId in knowledgeTagIds &&
                when (link.targetType) {
                    KnowledgeRepository.TargetNote -> link.targetId in backupNoteIds
                    KnowledgeRepository.TargetAttachment -> link.targetId in backupAttachmentIds
                    KnowledgeRepository.TargetAnnotation -> link.targetId in backupAnnotationIds
                    else -> false
                }
        }
        val preferences = vaultPreferences.userPreferences.first()
        val courses = courseDao.getAllCourses().filter { it.rootFolderId == null || it.rootFolderId in folderIds }
        val courseIds = courses.map { it.id }.toSet()
        val courseConceptCards = courseDao.getAllConceptCards().filter { it.courseId in courseIds }
        val legacyCourseFolders = courseDao.getAllLegacyFolders().filter { it.courseId in courseIds }
        val legacyCourseFolderIds = legacyCourseFolders.map { it.id }.toSet()
        val legacyCourseNotes = courseDao.getAllLegacyNotes().filter { it.courseId in courseIds && it.folderId in legacyCourseFolderIds }
        val legacyCourseStickyNotes = courseDao.getAllLegacyStickyNotes().filter { it.courseId in courseIds }
        val notebookStickyNotes = notebookStickyNoteDao.getAll()

        return BackupSnapshot(
            courses = courses,
            courseConceptCards = courseConceptCards,
            legacyCourseFolders = legacyCourseFolders,
            legacyCourseNotes = legacyCourseNotes,
            legacyCourseStickyNotes = legacyCourseStickyNotes,
            folders = folders,
            folderStickyNotes = folderStickyNotes,
            notebookStickyNotes = notebookStickyNotes,
            notes = notes,
            blocks = blocks,
            tags = tags,
            tagRefs = tagRefs,
            tables = tables,
            noteVersions = noteVersions,
            attachments = attachments,
            pdfReadingProgress = pdfReadingProgress,
            pdfAnnotations = pdfAnnotations,
            pdfAnnotationSegments = pdfAnnotationSegments,
            sourceBacklinks = sourceBacklinks,
            knowledgeTags = knowledgeTags,
            knowledgeTagLinks = knowledgeTagLinks,
            preferences = preferences,
        )
    }

    private fun verifyBackupFile(file: File, exported: BackupResult): BackupVerificationResult {
        val entries = mutableMapOf<String, String>()
        val fileEntries = mutableSetOf<String>()
        ZipInputStream(file.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    if (entry.name.startsWith("files/")) {
                        validateAttachmentEntryName(entry.name.removePrefix("files/"))
                        fileEntries += entry.name
                        zip.discardCurrentEntryBytes()
                    } else {
                        entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        BackupCompatibilityPolicy.removeRetiredMetadata(entries)

        validateManifest(entries["manifest.json"])
        val notes = entries.requireJsonArray("notes.json")
        val folderStickyNotes = entries.optionalJsonArray("folder_sticky_notes.json")
        val blocks = entries.requireJsonArray("blocks.json")
        val tables = entries.requireJsonArray("note_tables.json")
        val attachments = entries.requireJsonArray("attachments.json")
        val pdfReadingProgress = entries.optionalJsonArray("pdf_reading_progress.json")
        val pdfAnnotations = entries.optionalJsonArray("pdf_annotations.json")
        val pdfAnnotationSegments = entries.optionalJsonArraySafely(PDF_ANNOTATION_GEOMETRY_FILE)
        val sourceBacklinks = entries.optionalJsonArray("source_backlinks.json")
        val courses = entries.optionalJsonArray("courses.json")
        val courseConceptCards = entries.optionalJsonArray("course_concept_cards.json")
        val legacyCourseFolders = entries.optionalJsonArray("course_folders.json")
        val legacyCourseNotes = entries.optionalJsonArray("course_notes.json")
        val legacyCourseStickyNotes = entries.optionalJsonArray("course_sticky_notes.json")
        val notebookStickyNotes = entries.optionalJsonArray("notebook_sticky_notes.json")
        val knowledgeTags = entries.optionalJsonArray("knowledge_tags.json")
        val knowledgeTagLinks = entries.optionalJsonArray("knowledge_tag_links.json")
        entries["settings.json"]?.let { validateBackupSettings(JSONObject(it)) }
        entries.requireJsonArray("folders.json")
        entries.requireJsonArray("tags.json")
        entries.requireJsonArray("note_tags.json")

        check(notes.length() == exported.noteCount) {
            "Backup note count changed while verifying."
        }
        check(attachments.length() == exported.attachmentCount) {
            "Backup attachment count changed while verifying."
        }

        val folderJson = entries.requireJsonArray("folders.json")
        val folderIds = List(folderJson.length()) { index ->
            folderJson.getJSONObject(index).getString("id")
        }.toSet()
        val folderModeById = List(folderJson.length()) { index -> folderJson.getJSONObject(index) }
            .associate { it.getString("id") to it.optString("mode") }
        check(folderIds.size == folderJson.length()) { "Backup contains duplicate folder IDs." }
        validateFolderHierarchy(folderJson, folderIds)
        val noteIds = List(notes.length()) { index -> notes.getJSONObject(index).getString("id") }.toSet()
        check(noteIds.size == notes.length()) { "Backup contains duplicate note IDs." }
        val courseIds = mutableSetOf<String>()
        List(courses.length()) { index -> courses.getJSONObject(index) }.forEach { course ->
            check(courseIds.add(course.getString("id"))) { "Backup contains duplicate course IDs." }
            val rootFolderId = course.optNullableString("rootFolderId")
            val lastOpenedNoteId = course.optNullableString("lastOpenedNoteId")
            check(rootFolderId == null || rootFolderId in folderIds) {
                "Backup contains a course without a matching workspace folder."
            }
            check(rootFolderId == null || folderModeById[rootFolderId] == "course:${course.getString("id")}") {
                "Backup contains a course linked to the wrong workspace folder."
            }
            check(lastOpenedNoteId == null || lastOpenedNoteId in noteIds) {
                "Backup contains a course Continue lesson without a matching note."
            }
        }
        val conceptIds = mutableSetOf<String>()
        List(courseConceptCards.length()) { index -> courseConceptCards.getJSONObject(index) }.forEach { concept ->
            check(conceptIds.add(concept.getString("id"))) { "Backup contains duplicate course concept IDs." }
            check(concept.getString("courseId") in courseIds) {
                "Backup contains a concept card without a matching course."
            }
            check(concept.getString("term").isNotBlank()) { "Backup contains a concept card without a term." }
        }
        val legacyCourseFolderIds = mutableSetOf<String>()
        List(legacyCourseFolders.length()) { index -> legacyCourseFolders.getJSONObject(index) }.forEach { folder ->
            check(legacyCourseFolderIds.add(folder.getString("id"))) { "Backup contains duplicate legacy course folder IDs." }
            check(folder.getString("courseId") in courseIds) { "Backup contains a legacy course folder without a matching course." }
        }
        val legacyCourseNoteIds = mutableSetOf<String>()
        List(legacyCourseNotes.length()) { index -> legacyCourseNotes.getJSONObject(index) }.forEach { note ->
            check(legacyCourseNoteIds.add(note.getString("id"))) { "Backup contains duplicate legacy course note IDs." }
            check(note.getString("courseId") in courseIds && note.getString("folderId") in legacyCourseFolderIds) {
                "Backup contains a legacy course note without its matching course folder."
            }
        }
        val legacyStickyIds = mutableSetOf<String>()
        List(legacyCourseStickyNotes.length()) { index -> legacyCourseStickyNotes.getJSONObject(index) }.forEach { sticky ->
            check(legacyStickyIds.add(sticky.getString("id"))) { "Backup contains duplicate legacy course sticky note IDs." }
            check(sticky.getString("courseId") in courseIds) { "Backup contains a legacy course sticky note without a matching course." }
        }
        val stickyNoteIds = mutableSetOf<String>()
        List(folderStickyNotes.length()) { index -> folderStickyNotes.getJSONObject(index) }.forEach { stickyNote ->
            check(stickyNoteIds.add(stickyNote.getString("id"))) {
                "Backup contains duplicate Sticky Note IDs."
            }
            check(stickyNote.getString("folderId") in folderIds) {
                "Backup contains a Sticky Note without a matching folder."
            }
            check(stickyNote.getString("text").isNotBlank()) {
                "Backup contains an empty Sticky Note."
            }
        }

        List(notes.length()) { index -> notes.getJSONObject(index) }.forEach { note ->
            val folderId = note.optNullableString("folderId")
            check(folderId == null || folderId in folderIds) {
                "Backup contains a note without a matching folder."
            }
        }
        List(blocks.length()) { index -> blocks.getJSONObject(index) }.forEach { block ->
            check(block.getString("noteId") in noteIds) { "Backup contains a block without a matching note." }
            if (block.getString("type") == "rich_text") {
                val content = JSONObject(block.getString("content"))
                val text = content.optString("text")
                val marks = content.optJSONArray("styleMarks") ?: JSONArray()
                List(marks.length()) { index -> marks.getJSONObject(index) }.forEach { mark ->
                    val start = mark.getInt("start")
                    val end = mark.getInt("end")
                    check(start in 0..text.length && end in 0..text.length && start < end) {
                        "Backup contains an invalid rich text style range."
                    }
                    check(mark.getString("style").isNotBlank()) {
                        "Backup contains an invalid rich text style."
                    }
                }
                val links = content.optJSONArray("noteLinks") ?: JSONArray()
                List(links.length()) { index -> links.getJSONObject(index) }.forEach { link ->
                    val start = link.getInt("start")
                    val end = link.getInt("end")
                    check(start in 0..text.length && end in 0..text.length && start < end) {
                        "Backup contains an invalid note link range."
                    }
                    check(link.getString("noteId") in noteIds) {
                        "Backup contains a note link without a matching note."
                    }
                }
            }
        }
        List(tables.length()) { index -> tables.getJSONObject(index) }.forEach { table ->
            check(table.getString("noteId") in noteIds) { "Backup contains a table without a matching note." }
            val rows = table.getInt("rowCount").coerceIn(1, 10)
            val columns = table.getInt("columnCount").coerceIn(1, 10)
            table.getString("cellsJson").toCellsArray(rows, columns)
        }
        val missingClaimedAttachmentIds = mutableSetOf<String>()
        List(attachments.length()) { index -> attachments.getJSONObject(index) }.forEach { attachment ->
            val noteId = attachment.optString("noteId")
            val libraryFolderId = attachment.optNullableString("libraryFolderId")
            check(noteId in noteIds || noteId.isBlank() || (libraryFolderId != null && libraryFolderId in folderIds)) {
                "Backup contains an attachment without a matching note or library folder."
            }
            val entry = attachment.optString("fileEntry")
            if (entry.isBlank()) {
                missingClaimedAttachmentIds += attachment.getString("id")
            } else if (entry !in fileEntries) {
                // Older Drive backups can contain metadata for a file that was not uploaded.
                // Keep the backup restorable and let restoreBackup report the skipped file count.
                missingClaimedAttachmentIds += attachment.getString("id")
            }
        }
        check(
            List(attachments.length()) { index -> attachments.getJSONObject(index).getString("id") }.toSet().size == attachments.length(),
        ) {
            "Backup contains duplicate attachment IDs."
        }
        val backupAttachmentIds = List(attachments.length()) { index ->
            attachments.getJSONObject(index).getString("id")
        }.toSet()
        List(pdfReadingProgress.length()) { index -> pdfReadingProgress.getJSONObject(index) }.forEach { progress ->
            check(progress.getString("attachmentId") in backupAttachmentIds) {
                "Backup contains PDF progress without a matching attachment."
            }
            val pageCount = progress.getInt("pageCount")
            val pageIndex = progress.getInt("pageIndex")
            check(pageCount > 0 && pageIndex in 0 until pageCount) {
                "Backup contains invalid PDF reading progress."
            }
        }
        val activeAnnotationIds = List(pdfAnnotations.length()) { index -> pdfAnnotations.getJSONObject(index).getString("id") }.toSet()
        check(activeAnnotationIds.size == pdfAnnotations.length()) { "Backup contains duplicate PDF annotation IDs." }
        List(pdfAnnotations.length()) { index -> pdfAnnotations.getJSONObject(index) }.forEach { annotation ->
            check(annotation.getString("attachmentId") in backupAttachmentIds) {
                "Backup contains a PDF annotation without a matching attachment."
            }
            val sourceFolderId = annotation.optNullableString("libraryFolderId")
            val displayFolderId = annotation.optNullableString("displayFolderId")
            check(sourceFolderId == null || sourceFolderId in folderIds) {
                "Backup contains a PDF annotation source folder without a matching folder."
            }
            check(displayFolderId == null || displayFolderId in folderIds) {
                "Backup contains a PDF annotation display folder without a matching folder."
            }
            val annotationType = annotation.optString("annotationType", PdfAnnotationEntity.TYPE_HIGHLIGHT).ifBlank {
                PdfAnnotationEntity.TYPE_HIGHLIGHT
            }
            check(annotationType in setOf(PdfAnnotationEntity.TYPE_HIGHLIGHT, PdfAnnotationEntity.TYPE_TEXT_BOX, PdfAnnotationEntity.TYPE_PAGE_NOTE)) {
                "Backup contains an invalid PDF annotation type."
            }
            val left = annotation.getDouble("left")
            val top = annotation.getDouble("top")
            val right = annotation.getDouble("right")
            val bottom = annotation.getDouble("bottom")
            check(left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite() && left < right && top < bottom) {
                "Backup contains an invalid PDF annotation rectangle."
            }
            check(annotation.getString("color") in setOf("yellow", "blue", "green", "red", "black")) {
                "Backup contains an invalid PDF annotation colour."
            }
            check(annotation.optString("backgroundColor", PdfAnnotationEntity.BACKGROUND_NONE) in setOf(PdfAnnotationEntity.BACKGROUND_NONE, "white", "yellow", "blue", "green", "red")) {
                "Backup contains an invalid PDF text box background."
            }
            check(annotation.optDouble("textSize", 16.0).isFinite() && annotation.optDouble("textSize", 16.0) in 6.0..72.0) {
                "Backup contains an invalid PDF text box size."
            }
        }
        val segmentKeys = mutableSetOf<String>()
        pdfAnnotationSegments.mapJsonObjectsSafely { segment ->
            val entity = segment.toPdfAnnotationSegmentEntityOrNull() ?: return@mapJsonObjectsSafely
            check(entity.annotationId in activeAnnotationIds) {
                "Backup contains PDF selection geometry without a matching annotation."
            }
            check(segmentKeys.add("${entity.annotationId}:${entity.orderIndex}")) {
                "Backup contains duplicate PDF selection geometry."
            }
        }
        val sourceBacklinkIds = List(sourceBacklinks.length()) { index -> sourceBacklinks.getJSONObject(index).getString("id") }.toSet()
        check(sourceBacklinkIds.size == sourceBacklinks.length()) { "Backup contains duplicate source reference IDs." }
        List(sourceBacklinks.length()) { index -> sourceBacklinks.getJSONObject(index) }.forEach { link ->
            check(link.getString("noteId") in noteIds) { "Backup contains a source link without a matching note." }
            check(link.getString("attachmentId") in backupAttachmentIds) { "Backup contains a source link without a matching attachment." }
            val annotationId = link.optNullableString("annotationId")
            check(annotationId == null || annotationId in activeAnnotationIds) {
                "Backup contains a source link without a matching annotation."
            }
        }
        val knowledgeTagIds = List(knowledgeTags.length()) { index -> knowledgeTags.getJSONObject(index).getString("id") }.toSet()
        check(knowledgeTagIds.size == knowledgeTags.length()) { "Backup contains duplicate knowledge tag IDs." }
        val knowledgeTagNames = List(knowledgeTags.length()) { index -> knowledgeTags.getJSONObject(index).getString("name").lowercase() }.toSet()
        check(knowledgeTagNames.size == knowledgeTags.length()) { "Backup contains duplicate knowledge tag names." }
        val knowledgeTagLinkKeys = mutableSetOf<String>()
        List(knowledgeTagLinks.length()) { index -> knowledgeTagLinks.getJSONObject(index) }.forEach { link ->
            check(link.getString("tagId") in knowledgeTagIds) { "Backup contains a tag link without a matching tag." }
            check(knowledgeTagLinkKeys.add("${link.getString("tagId")}:${link.getString("targetType")}:${link.getString("targetId")}")) {
                "Backup contains duplicate tag links."
            }
            when (link.getString("targetType")) {
                KnowledgeRepository.TargetNote -> check(link.getString("targetId") in noteIds) { "Backup contains a tag link without a matching note." }
                KnowledgeRepository.TargetAttachment -> check(link.getString("targetId") in backupAttachmentIds) { "Backup contains a tag link without a matching attachment." }
                KnowledgeRepository.TargetAnnotation -> check(link.getString("targetId") in activeAnnotationIds) { "Backup contains a tag link without a matching annotation." }
                else -> error("Backup contains an invalid tag link target.")
            }
        }

        return BackupVerificationResult(
            valid = true,
            message = buildString {
                append("Backup check passed: ${exported.noteCount} notes, ${exported.attachmentCount} attachments, ${tables.length()} tables.")
                if (missingClaimedAttachmentIds.isNotEmpty()) {
                    append(" ${missingClaimedAttachmentIds.size} unavailable attachment file(s) will be skipped on restore.")
                }
            },
        )
    }

    private suspend fun restoreBackup(input: InputStream): BackupResult = vaultPreferences.backupJournal.binaryMutex.withLock {
        vaultPreferences.backupJournal.invalidateBaseline("restore_requires_verified_baseline")
        restoreBackupContents(input)
    }

    private suspend fun restoreBackupContents(input: InputStream): BackupResult {
        val entries = mutableMapOf<String, String>()
        val restoredFiles = mutableMapOf<String, File>()
        val restoredFingerprints = mutableMapOf<String, BackupByteFingerprint>()
        try {
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        if (entry.name.startsWith("files/")) {
                            val attachmentId = entry.name.removePrefix("files/")
                            validateAttachmentEntryName(attachmentId)
                            val file = File(context.cacheDir, "restore-$attachmentId").apply {
                                parentFile?.mkdirs()
                            }
                            file.outputStream().use { zip.copyTo(it) }
                            restoredFiles[attachmentId] = file
                        } else {
                            entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            BackupCompatibilityPolicy.removeRetiredMetadata(entries)

            validateManifest(entries["manifest.json"])

            val permanentDeletions = readPermanentBackupDeletions(entries)
            val folders = entries.requireJsonArray("folders.json").mapJson { it.toBackupFolderEntity() }
            val restoredFolderIds = folders.map { it.id }.toSet()
            val folderStickyNotes = entries.optionalJsonArray("folder_sticky_notes.json")
                .mapJson { it.toFolderStickyNoteEntity() }
                .filter { it.folderId in restoredFolderIds && it.text.isNotBlank() }
            val restoredNotes = entries.requireJsonArray("notes.json").mapJson { it.toNoteEntity() }
            val missingFolderNotes = NoteRelationshipGraph.withMissingFolders(restoredNotes, restoredFolderIds)
            check(missingFolderNotes.isEmpty()) {
                val note = missingFolderNotes.first()
                "Restore contains note \"${note.title}\" (${note.id}) without matching folder ${note.folderId}."
            }
            val notes = NoteRelationshipGraph.sanitizedForPersistence(restoredNotes)
            val restoredNoteIds = notes.map { it.id }.toSet()
            val courses = entries.optionalJsonArray("courses.json")
                .mapJson { it.toCourseEntity() }
                .filter { it.rootFolderId == null || it.rootFolderId in restoredFolderIds }
                .map { course ->
                    if (course.lastOpenedNoteId == null || course.lastOpenedNoteId in restoredNoteIds) course
                    else course.copy(lastOpenedNoteId = null)
                }
            val restoredCourseIds = courses.map { it.id }.toSet()
            val courseConceptCards = entries.optionalJsonArray("course_concept_cards.json")
                .mapJson { it.toCourseConceptCardEntity() }
                .filter { it.courseId in restoredCourseIds && it.term.isNotBlank() }
            val legacyCourseFolders = entries.optionalJsonArray("course_folders.json")
                .mapJson { it.toCourseFolderEntity() }
                .filter { it.courseId in restoredCourseIds }
            val legacyCourseFolderIds = legacyCourseFolders.map { it.id }.toSet()
            val legacyCourseNotes = entries.optionalJsonArray("course_notes.json")
                .mapJson { it.toCourseNoteEntity() }
                .filter { it.courseId in restoredCourseIds && it.folderId in legacyCourseFolderIds }
            val legacyCourseStickyNotes = entries.optionalJsonArray("course_sticky_notes.json")
                .mapJson { it.toCourseStickyNoteEntity() }
                .filter { it.courseId in restoredCourseIds && it.text.isNotBlank() }
            val notebookStickyNotes = entries.optionalJsonArray("notebook_sticky_notes.json")
                .mapJson { it.toNotebookStickyNoteEntity() }
                .filter { it.id.isNotBlank() && it.text.isNotBlank() }
            val blocks = entries.requireJsonArray("blocks.json")
                .mapJson { it.toBlockEntity() }
                .filter { it.noteId in restoredNoteIds }
            val tags = entries.requireJsonArray("tags.json").mapJson { it.toTagEntity() }
            val tagRefs = entries.requireJsonArray("note_tags.json")
                .mapJson { it.toNoteTagCrossRef() }
                .filter { it.noteId in restoredNoteIds }
            val tables = entries.requireJsonArray("note_tables.json")
                .mapJson { it.toNoteTableEntity() }
                .filter { it.noteId in restoredNoteIds }
            val noteVersions = entries.optionalJsonArray("note_versions.json")
                .mapJson { it.toNoteVersionEntity() }
                .filter { it.noteId in restoredNoteIds }
            val attachmentsJson = entries.requireJsonArray("attachments.json")
            val missingAttachmentFileIds = attachmentsJson.unavailableAttachmentFileIds(restoredFiles.keys)
            val restoredLibraryFolderIds = folders.map { it.id }.toSet()
            val attachments = attachmentsJson
                .mapJson { json -> json.toAttachmentEntity(restoredFiles[json.getString("id")], restoredFingerprints) }
                .filterNot { it.id in missingAttachmentFileIds }
                .filter {
                    it.noteId in restoredNoteIds || it.noteId.isBlank() || it.libraryFolderId in restoredLibraryFolderIds
                }
            val orderedAttachments = attachments.withSeededLibraryOrder(folders)
            val restoredAttachmentIds = attachments.map { it.id }.toSet()
            val pdfReadingProgress = entries.optionalJsonArray("pdf_reading_progress.json")
                .mapJson { it.toPdfReadingProgressEntity() }
                .filter {
                    it.attachmentId in restoredAttachmentIds &&
                        it.pageCount > 0 &&
                        it.pageIndex in 0 until it.pageCount
                }
            val pdfAnnotations = entries.optionalJsonArray("pdf_annotations.json")
                .mapJson { it.toPdfAnnotationEntity() }
                .filter {
                    it.attachmentId in restoredAttachmentIds &&
                        it.hasRestorablePdfAnnotationGeometry() &&
                        (it.libraryFolderId == null || it.libraryFolderId in restoredLibraryFolderIds) &&
                        (it.displayFolderId == null || it.displayFolderId in restoredLibraryFolderIds)
                }
            val restoredAnnotationIds = pdfAnnotations.map { it.id }.toSet()
            val pdfAnnotationSegments = entries.optionalJsonArraySafely(PDF_ANNOTATION_GEOMETRY_FILE)
                .mapJsonObjectsSafely { it.toPdfAnnotationSegmentEntityOrNull() }
                .filter { it.annotationId in restoredAnnotationIds }
                .distinctBy { it.annotationId to it.orderIndex }
            val sourceBacklinks = entries.optionalJsonArray("source_backlinks.json")
                .mapJson { it.toSourceBacklinkEntity() }
                .filter {
                    it.noteId in restoredNoteIds &&
                        it.attachmentId in restoredAttachmentIds &&
                        (it.annotationId == null || it.annotationId in restoredAnnotationIds)
                }
            val knowledgeTags = entries.optionalJsonArray("knowledge_tags.json").mapJson { it.toKnowledgeTagEntity() }
            val knowledgeTagIds = knowledgeTags.map { it.id }.toSet()
            val knowledgeTagLinks = entries.optionalJsonArray("knowledge_tag_links.json")
                .mapJson { it.toKnowledgeTagLinkEntity() }
                .filter {
                    it.tagId in knowledgeTagIds &&
                        when (it.targetType) {
                            KnowledgeRepository.TargetNote -> it.targetId in restoredNoteIds
                            KnowledgeRepository.TargetAttachment -> it.targetId in restoredAttachmentIds
                            KnowledgeRepository.TargetAnnotation -> it.targetId in restoredAnnotationIds
                            else -> false
                        }
                }
            val backedUpPreferences = entries["settings.json"]?.let { JSONObject(it).toValidatedBackupPreferences() }

            BackupChangeJournal(database).withRestoreOrigin {
                val changedFolders = changedRestoreRows(folders, folderDao.getAllIncludingDeleted()) { it.id }
                if (changedFolders.isNotEmpty()) folderDao.upsertAll(changedFolders)
                if (courses.isNotEmpty()) courseDao.upsertCourses(courses)
                if (courseConceptCards.isNotEmpty()) courseDao.upsertConceptCards(courseConceptCards)
                if (legacyCourseFolders.isNotEmpty()) courseDao.upsertLegacyFolders(legacyCourseFolders)
                if (legacyCourseNotes.isNotEmpty()) courseDao.upsertLegacyNotes(legacyCourseNotes)
                if (legacyCourseStickyNotes.isNotEmpty()) courseDao.upsertLegacyStickyNotes(legacyCourseStickyNotes)
                if (folderStickyNotes.isNotEmpty()) folderStickyNoteDao.upsertAll(folderStickyNotes)
                if (notebookStickyNotes.isNotEmpty()) notebookStickyNoteDao.upsertAll(notebookStickyNotes)
                val changedNotes = changedRestoreRows(notes, noteDao.getAllIncludingDeleted()) { it.id }
                if (changedNotes.isNotEmpty()) noteDao.upsertAll(changedNotes)
                if (blocks.isNotEmpty()) blockDao.upsertAll(blocks)
                if (tags.isNotEmpty()) tagDao.upsertAll(tags)
                if (tagRefs.isNotEmpty()) tagDao.upsertRefs(tagRefs)
                if (tables.isNotEmpty()) noteTableDao.upsertAll(tables)
                if (noteVersions.isNotEmpty()) noteVersionDao.upsertAll(noteVersions)
                if (orderedAttachments.isNotEmpty()) attachmentDao.upsertAll(orderedAttachments)
                orderedAttachments.forEach { attachment ->
                    restoredFingerprints[attachment.id]?.let { backupBinaries.persistWritten(attachment, it, mutated = false) }
                }
                val existingAnnotationIdsForRestoredAttachments = if (restoredAttachmentIds.isEmpty()) {
                    emptyList()
                } else {
                    pdfAnnotationDao.getAll()
                        .filter { it.attachmentId in restoredAttachmentIds }
                        .map { it.id }
                }
                if (restoredAttachmentIds.isNotEmpty()) {
                    pdfReadingProgressDao.deleteForAttachments(restoredAttachmentIds.toList())
                    pdfAnnotationDao.deleteForAttachments(restoredAttachmentIds.toList())
                    sourceBacklinkDao.deleteForAttachments(restoredAttachmentIds.toList())
                    knowledgeTagDao.deleteLinksForTargets(KnowledgeRepository.TargetAttachment, restoredAttachmentIds.toList())
                }
                if (restoredNoteIds.isNotEmpty()) {
                    sourceBacklinkDao.deleteForNotes(restoredNoteIds.toList())
                    knowledgeTagDao.deleteLinksForTargets(KnowledgeRepository.TargetNote, restoredNoteIds.toList())
                }
                val annotationIdsToClear = (existingAnnotationIdsForRestoredAttachments + restoredAnnotationIds).distinct()
                if (annotationIdsToClear.isNotEmpty()) {
                    knowledgeTagDao.deleteLinksForTargets(KnowledgeRepository.TargetAnnotation, annotationIdsToClear)
                }
                if (pdfReadingProgress.isNotEmpty()) pdfReadingProgressDao.upsertAll(pdfReadingProgress)
                if (pdfAnnotations.isNotEmpty()) pdfAnnotationDao.upsertAll(pdfAnnotations)
                if (pdfAnnotationSegments.isNotEmpty()) pdfAnnotationSegmentDao.upsertAll(pdfAnnotationSegments)
                if (sourceBacklinks.isNotEmpty()) sourceBacklinkDao.upsertAll(sourceBacklinks)
                if (knowledgeTags.isNotEmpty()) knowledgeTagDao.upsertTags(knowledgeTags)
                if (knowledgeTagLinks.isNotEmpty()) knowledgeTagDao.upsertLinks(knowledgeTagLinks)
                permanentDeletions.forEach { change ->
                    val (sql, args) = permanentBackupDeletionSql(change)
                    database.openHelper.writableDatabase.execSQL(sql, args)
                }
                noteDao.clearMissingFolderReferences()
            }
            backedUpPreferences?.let {
                vaultPreferences.restoreBackedUpPreferences(it)
                dashboardActivityRepository?.applyRestoredState(
                    folderPins = it.dashboardFolderPins,
                    activityJson = it.dashboardActivity,
                    pinnedOrder = it.dashboardPinnedOrder,
                )
            }

            return BackupResult(
                folderCount = folders.size,
                noteCount = notes.size,
                attachmentCount = attachments.size,
                missingAttachmentCount = missingAttachmentFileIds.size,
            )
        } finally {
            restoredFiles.values.forEach { it.delete() }
        }
    }

    private fun JSONObject.toAttachmentEntity(restoredFile: File?, fingerprints: MutableMap<String, BackupByteFingerprint>): AttachmentEntity {
        val id = getString("id")
        val noteId = optString("noteId")
        val libraryFolderId = optNullableString("libraryFolderId")
        validateBackupPathSegment(id)
        if (noteId.isNotBlank()) validateBackupPathSegment(noteId)
        if (!libraryFolderId.isNullOrBlank()) validateBackupPathSegment(libraryFolderId)
        val fileName = getString("fileName").sanitizeBackupFileName().ifBlank { "attachment-$id" }
        val storageRoot = if (!libraryFolderId.isNullOrBlank()) "library/$libraryFolderId" else "attachments/$noteId"
        val targetFile = File(context.filesDir, "$storageRoot/${id}_$fileName").apply {
            parentFile?.mkdirs()
            if (restoredFile != null) {
                backupBinaries.invalidateBeforeRestoreWrite(id)
                fingerprints[id] = restoredFile.inputStream().use { input -> outputStream().use { fingerprintBackupBytes(input, it) } }
            }
        }
        return AttachmentEntity(
            id = id,
            noteId = noteId,
            libraryFolderId = libraryFolderId,
            fileName = fileName,
            mimeType = getString("mimeType"),
            sizeBytes = getLong("sizeBytes"),
            localPath = targetFile.absolutePath,
            remoteUrl = optNullableString("remoteUrl"),
            isPinned = optBoolean("isPinned", false),
            createdAt = getLong("createdAt"),
            deletedAt = optNullableLong("deletedAt"),
            orderIndex = optionalLibraryOrder(opt("orderIndex")),
        )
    }

}

private fun validateManifest(manifestText: String?) {
    val manifest = manifestText?.let { JSONObject(it) }
        ?: error("Selected file is not a Vault backup")
    val format = manifest.optString("format")
    val version = manifest.optInt("version", -1)
    if (format != "myvault-backup") {
        error("Selected file is not a Vault backup")
    }
    if (version != 1) {
        error("This backup version is not supported")
    }
}

private fun validateBackupSettings(settings: JSONObject) {
    check(settings.optInt("schemaVersion", 1) == 1) { "Backup contains unsupported settings data." }
    settings.optString("theme").takeIf { it.isNotBlank() } ?: error("Backup settings are missing theme.")
    settings.optString("workspace").takeIf { it.isNotBlank() } ?: error("Backup settings are missing workspace.")
    validateQuranPosition(
        surahNumber = settings.optInt("quranLastReadSurah", 1),
        ayahNumber = settings.optInt("quranLastReadAyah", 1),
        message = "Backup contains invalid Qur'an reading position.",
    )
    check(settings.optInt("quranArabicFontPercent", 100) in 70..140) { "Backup contains invalid Qur'an font size." }
    check(settings.optInt("quranTranslationFontPercent", 100) in 80..130) { "Backup contains invalid Qur'an translation font size." }
    check(
        settings.optString(
            "quranTranslationSource",
            QuranTranslationSource.SahihInternational.storedValue,
        ) in QuranTranslationSource.entries.map { it.storedValue },
    ) { "Backup contains an unsupported Qur'an translation source." }
    check(settings.optDouble("quranAudioPlaybackSpeed", 1.0) in 0.5..2.0) { "Backup contains invalid Qur'an audio speed." }
    check(settings.optString("libraryViewMode", "list") in setOf("list", "grid", "icons")) {
        "Backup contains invalid Library display mode."
    }
    settings.optJSONObject("libraryViewModesByLocation")?.let { modes ->
        val keys = modes.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            check(key.isNotBlank() && !key.contains("/") && !key.contains("..")) {
                "Backup contains invalid Library display scope."
            }
            check(modes.optString(key) in setOf("list", "grid", "icons")) {
                "Backup contains invalid Library folder display mode."
            }
        }
    }
    settings.optJSONArray("expandedFolderIds")?.let { folderIds ->
        val seen = mutableSetOf<String>()
        for (index in 0 until folderIds.length()) {
            val folderId = folderIds.optString(index)
            check(folderId.isNotBlank() && !folderId.contains("/") && !folderId.contains("..")) {
                "Backup contains invalid expanded folder state."
            }
            check(seen.add(folderId)) { "Backup contains duplicate expanded folder state." }
        }
    }
    settings.optJSONArray("quranBookmarkedVerses")?.let { bookmarks ->
        val seen = mutableSetOf<String>()
        for (index in 0 until bookmarks.length()) {
            val verseKey = bookmarks.optString(index)
            check(seen.add(verseKey)) { "Backup contains duplicate Qur'an bookmarks." }
            validateVerseKey(verseKey, "Backup contains invalid Qur'an bookmark data.")
        }
    }
    settings.optJSONArray("quranRecentLocations")?.let { recents ->
        val seen = mutableSetOf<String>()
        for (index in 0 until recents.length()) {
            val recent = recents.optJSONObject(index) ?: error("Backup contains invalid Qur'an recent reading data.")
            val surahNumber = recent.optInt("surahNumber", 0)
            val ayahNumber = recent.optInt("ayahNumber", 0)
            validateQuranPosition(surahNumber, ayahNumber, "Backup contains invalid Qur'an recent reading data.")
            check(recent.optLong("lastReadAt", 0L) >= 0L) { "Backup contains invalid Qur'an recent reading time." }
            check(seen.add("$surahNumber:$ayahNumber")) { "Backup contains duplicate Qur'an recent reading entries." }
        }
    }
    settings.optJSONArray("quranMemorizationRecords")?.let(::validateQuranMemorizationRecords)
    settings.optJSONArray("quranMemorizationAttempts")?.let(::validateQuranMemorizationAttempts)
    settings.optJSONArray("quranSurahMemorizationAttempts")?.let(::validateQuranSurahMemorizationAttempts)
    settings.optJSONArray("dashboardFolderPins")?.let { pins ->
        val seen = mutableSetOf<String>()
        for (index in 0 until pins.length()) {
            val pinId = pins.optString(index)
            check(pinId.isNotBlank() && !pinId.contains("/") && !pinId.contains("..")) {
                "Backup contains invalid dashboard folder pin state."
            }
            check(seen.add(pinId)) { "Backup contains duplicate dashboard folder pin state." }
        }
    }
    settings.optJSONArray("dashboardPinnedOrder")?.let { order ->
        val seen = mutableSetOf<String>()
        for (index in 0 until order.length()) {
            val key = order.optString(index)
            check(key.isNotBlank() && !key.contains("..")) {
                "Backup contains invalid dashboard pinned order."
            }
            check(seen.add(key)) { "Backup contains duplicate dashboard pinned order." }
        }
    }
    if (settings.has("dashboardActivity") && !settings.isNull("dashboardActivity")) {
        val activity = settings.optJSONObject("dashboardActivity")
        check(activity != null || settings.optString("dashboardActivity").isNotBlank()) {
            "Backup contains invalid dashboard activity data."
        }
    }
}

internal fun JSONObject.toValidatedBackupPreferences(): VaultBackupPreferences {
    validateBackupSettings(this)
    return toBackupPreferences()
}

private fun validateQuranMemorizationRecords(records: JSONArray) {
    val seen = mutableSetOf<String>()
    for (index in 0 until records.length()) {
        val record = records.optJSONObject(index) ?: error("Backup contains invalid Qur'an memorisation data.")
        val surahNumber = record.optInt("surahNumber", 0)
        val ayahNumber = record.optInt("ayahNumber", 0)
        val verseKey = record.optString("verseKey")
        validateQuranPosition(surahNumber, ayahNumber, "Backup contains invalid Qur'an memorisation position.")
        check(verseKey == "$surahNumber:$ayahNumber") {
            "Backup contains mismatched Qur'an memorisation verse data."
        }
        check(seen.add(verseKey)) { "Backup contains duplicate Qur'an memorisation records." }
        val startedAt = record.optLong("startedAt", -1L)
        val lastReviewedAt = record.optLong("lastReviewedAt", -1L)
        val updatedAt = record.optLong("updatedAt", -1L)
        check(startedAt >= 0L && lastReviewedAt >= 0L && updatedAt >= 0L) {
            "Backup contains invalid Qur'an memorisation timestamps."
        }
        check(record.optInt("reviewCount", 0) >= 0) {
            "Backup contains invalid Qur'an memorisation review count."
        }
        if (!record.isNull("memorizedAt")) {
            check(record.optLong("memorizedAt", 0L) > 0L) {
                "Backup contains invalid Qur'an memorised timestamp."
            }
        }
    }
}

private fun validateQuranMemorizationAttempts(attempts: JSONArray) {
    val seen = mutableSetOf<String>()
    for (index in 0 until attempts.length()) {
        val attempt = attempts.optJSONObject(index) ?: error("Backup contains invalid Qur'an memorisation attempt data.")
        val parsed = attempt.toString().toQuranMemorizationSavedAttemptOrNull()
            ?: error("Backup contains invalid Qur'an memorisation attempt data.")
        validateQuranPosition(parsed.surahNumber, parsed.ayahNumber, "Backup contains invalid Qur'an memorisation attempt position.")
        check(parsed.verseKey == "${parsed.surahNumber}:${parsed.ayahNumber}") {
            "Backup contains mismatched Qur'an memorisation attempt verse data."
        }
        check(seen.add(parsed.attemptId)) { "Backup contains duplicate Qur'an memorisation attempts." }
    }
}

private fun validateQuranSurahMemorizationAttempts(attempts: JSONArray) {
    val seen = mutableSetOf<String>()
    for (index in 0 until attempts.length()) {
        val attempt = attempts.optJSONObject(index) ?: error("Backup contains invalid Qur'an surah test data.")
        val parsed = attempt.toString().toQuranSurahMemorizationSavedAttemptOrNull()
            ?: error("Backup contains invalid Qur'an surah test data.")
        val surah = quranCatalog.firstOrNull { it.num == parsed.surahNumber }
            ?: error("Backup contains invalid Qur'an surah test position.")
        check(parsed.totalAyahs == 0 || parsed.totalAyahs == surah.ayat) {
            "Backup contains mismatched Qur'an surah test data."
        }
        parsed.ayahResults.forEach { ayah ->
            validateQuranPosition(ayah.surahNumber, ayah.ayahNumber, "Backup contains invalid Qur'an surah test ayah data.")
            check(ayah.surahNumber == parsed.surahNumber && ayah.verseKey == "${ayah.surahNumber}:${ayah.ayahNumber}") {
                "Backup contains mismatched Qur'an surah test ayah data."
            }
        }
        check(seen.add(parsed.attemptId)) { "Backup contains duplicate Qur'an surah test attempts." }
    }
}

private fun validateVerseKey(verseKey: String, message: String) {
    val surahNumber = verseKey.substringBefore(':').toIntOrNull() ?: error(message)
    val ayahNumber = verseKey.substringAfter(':').toIntOrNull() ?: error(message)
    validateQuranPosition(surahNumber, ayahNumber, message)
}

private fun validateQuranPosition(surahNumber: Int, ayahNumber: Int, message: String) {
    val surah = quranCatalog.firstOrNull { it.num == surahNumber } ?: error(message)
    check(ayahNumber in 1..surah.ayat) { message }
}

private fun validateAttachmentEntryName(attachmentId: String) {
    if (attachmentId.isBlank() || attachmentId.contains("/") || attachmentId.contains("..")) {
        error("Backup contains an invalid attachment file")
    }
}

private fun validateFolderHierarchy(folders: JSONArray, folderIds: Set<String>) {
    val parentById = List(folders.length()) { index -> folders.getJSONObject(index) }
        .associate { folder ->
            val id = folder.getString("id")
            val parentId = folder.optNullableString("parentId")
            check(id.isNotBlank()) { "Backup contains a folder without an ID." }
            check(parentId == null || parentId in folderIds) {
                "Backup contains a folder without a matching parent."
            }
            check(parentId != id) { "Backup contains a folder that points to itself." }
            id to parentId
        }

    parentById.keys.forEach { folderId ->
        val seen = mutableSetOf<String>()
        var current: String? = folderId
        while (current != null) {
            check(seen.add(current)) { "Backup contains a circular folder hierarchy." }
            current = parentById[current]
        }
    }
}

private fun ZipInputStream.discardCurrentEntryBytes() {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (read(buffer) > 0) {
        // Drain large attachment entries during verification without holding them in memory.
    }
}

private fun validateBackupPathSegment(value: String) {
    if (value.isBlank() || value.contains("/") || value.contains("\\") || value.contains("..")) {
        error("Backup contains an invalid file path")
    }
}

data class BackupResult(
    val folderCount: Int,
    val noteCount: Int,
    val attachmentCount: Int,
    val missingAttachmentCount: Int = 0,
)

data class BackupVerificationResult(
    val valid: Boolean,
    val message: String,
)

private data class BackupSnapshot(
    val courses: List<CourseEntity>,
    val courseConceptCards: List<CourseConceptCardEntity>,
    val legacyCourseFolders: List<CourseFolderEntity>,
    val legacyCourseNotes: List<CourseNoteEntity>,
    val legacyCourseStickyNotes: List<CourseStickyNoteEntity>,
    val folders: List<FolderEntity>,
    val folderStickyNotes: List<FolderStickyNoteEntity>,
    val notebookStickyNotes: List<NotebookStickyNoteEntity>,
    val notes: List<NoteEntity>,
    val blocks: List<BlockEntity>,
    val tags: List<TagEntity>,
    val tagRefs: List<NoteTagCrossRef>,
    val tables: List<NoteTableEntity>,
    val noteVersions: List<NoteVersionEntity>,
    val attachments: List<AttachmentEntity>,
    val pdfReadingProgress: List<PdfReadingProgressEntity>,
    val pdfAnnotations: List<PdfAnnotationEntity>,
    val pdfAnnotationSegments: List<PdfAnnotationSegmentEntity>,
    val sourceBacklinks: List<SourceBacklinkEntity>,
    val knowledgeTags: List<KnowledgeTagEntity>,
    val knowledgeTagLinks: List<KnowledgeTagLinkEntity>,
    val preferences: VaultUserPreferences,
) {
    fun writeMetadataFiles(destinationDir: File) {
        destinationDir.writeJsonFile("manifest.json", manifestJson())
        destinationDir.writeJsonFile("settings.json", preferences.toBackupJson())
        destinationDir.writeJsonFile("courses.json", courses.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("course_concept_cards.json", courseConceptCards.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("course_folders.json", legacyCourseFolders.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("course_notes.json", legacyCourseNotes.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("course_sticky_notes.json", legacyCourseStickyNotes.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("folders.json", folders.toJsonArray { it.toBackupJsonObject() })
        destinationDir.writeJsonFile("folder_sticky_notes.json", folderStickyNotes.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("notebook_sticky_notes.json", notebookStickyNotes.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("notes.json", notes.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("blocks.json", blocks.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("tags.json", tags.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("note_tags.json", tagRefs.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("note_tables.json", tables.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("note_versions.json", noteVersions.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("attachments.json", attachments.toJsonArray { it.toBackupJson() })
        destinationDir.writeJsonFile("pdf_reading_progress.json", pdfReadingProgress.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("pdf_annotations.json", pdfAnnotations.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile(PDF_ANNOTATION_GEOMETRY_FILE, pdfAnnotationSegments.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("source_backlinks.json", sourceBacklinks.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("knowledge_tags.json", knowledgeTags.toJsonArray { it.toJson() })
        destinationDir.writeJsonFile("knowledge_tag_links.json", knowledgeTagLinks.toJsonArray { it.toJson() })
    }

    fun writeMetadataToZip(zip: ZipOutputStream) {
        zip.writeJson("manifest.json", manifestJson())
        zip.writeJson("settings.json", preferences.toBackupJson())
        zip.writeJson("courses.json", courses.toJsonArray { it.toJson() })
        zip.writeJson("course_concept_cards.json", courseConceptCards.toJsonArray { it.toJson() })
        zip.writeJson("course_folders.json", legacyCourseFolders.toJsonArray { it.toJson() })
        zip.writeJson("course_notes.json", legacyCourseNotes.toJsonArray { it.toJson() })
        zip.writeJson("course_sticky_notes.json", legacyCourseStickyNotes.toJsonArray { it.toJson() })
        zip.writeJson("folders.json", folders.toJsonArray { it.toBackupJsonObject() })
        zip.writeJson("folder_sticky_notes.json", folderStickyNotes.toJsonArray { it.toJson() })
        zip.writeJson("notebook_sticky_notes.json", notebookStickyNotes.toJsonArray { it.toJson() })
        zip.writeJson("notes.json", notes.toJsonArray { it.toJson() })
        zip.writeJson("blocks.json", blocks.toJsonArray { it.toJson() })
        zip.writeJson("tags.json", tags.toJsonArray { it.toJson() })
        zip.writeJson("note_tags.json", tagRefs.toJsonArray { it.toJson() })
        zip.writeJson("note_tables.json", tables.toJsonArray { it.toJson() })
        zip.writeJson("note_versions.json", noteVersions.toJsonArray { it.toJson() })
        zip.writeJson("attachments.json", attachments.toJsonArray { it.toBackupJson() })
        zip.writeJson("pdf_reading_progress.json", pdfReadingProgress.toJsonArray { it.toJson() })
        zip.writeJson("pdf_annotations.json", pdfAnnotations.toJsonArray { it.toJson() })
        zip.writeJson(PDF_ANNOTATION_GEOMETRY_FILE, pdfAnnotationSegments.toJsonArray { it.toJson() })
        zip.writeJson("source_backlinks.json", sourceBacklinks.toJsonArray { it.toJson() })
        zip.writeJson("knowledge_tags.json", knowledgeTags.toJsonArray { it.toJson() })
        zip.writeJson("knowledge_tag_links.json", knowledgeTagLinks.toJsonArray { it.toJson() })
    }
}

private fun manifestJson(): JSONObject =
    JSONObject()
        .put("format", "myvault-backup")
        .put("version", 1)
        .put("createdAt", System.currentTimeMillis())

private fun File.writeJsonFile(name: String, json: Any) {
    resolve(name).writeText(json.toString(), Charsets.UTF_8)
}

internal fun VaultUserPreferences.toBackupJson(): JSONObject =
    JSONObject()
        .put("schemaVersion", 1)
        .put("theme", theme.legacyStoredValue)
        .put("themeModeV2", theme.v2StoredValue)
        .put("workspace", workspace)
        .put("accentColor", accentColor)
        .put("fontSize", fontSize)
        .put("dashboardFontSize", dashboardFontSize)
        .put("noteFontSize", noteFontSize)
        .put("notePreview", notePreview)
        .put("defaultNoteView", defaultNoteView)
        .put("autoTagSuggestions", autoTagSuggestions)
        .put("securityLockEnabled", securityLockEnabled)
        .put("securityLockTimeoutMs", securityLockTimeoutMs)
        .put("quranLastReadSurah", quranLastReadSurah)
        .put("quranLastReadAyah", quranLastReadAyah)
        .put("quranArabicFontPercent", quranArabicFontPercent)
        .put("quranTranslationFontPercent", quranTranslationFontPercent)
        .put("quranTranslationEnabled", quranTranslationEnabled)
        .put("quranTranslationSource", quranTranslationSource)
        .put("quranTajweedEnabled", quranTajweedEnabled)
        .put("quranTafsirSourceId", quranTafsirSourceId)
        .put("quranAudioReciterId", quranAudioReciterId)
        .put("quranAudioPlaybackSpeed", quranAudioPlaybackSpeed.toDouble())
        .put("quranBookmarkedVerses", JSONArray(quranBookmarkedVerses.sorted()))
        .put("quranRecentLocations", quranRecentLocations.toJsonArray())
        .put("quranMemorizationRecords", quranMemorizationRecords.toMemorizationJsonArray())
        .put("quranMemorizationAttempts", quranMemorizationAttempts.toMemorizationAttemptJsonArray())
        .put("quranSurahMemorizationAttempts", quranSurahMemorizationAttempts.toSurahMemorizationAttemptJsonArray())
        .put("expandedFolderIds", JSONArray(expandedFolderIds.sorted()))
        .put("libraryViewMode", libraryViewMode)
        .put("libraryViewModesByLocation", libraryViewModesByLocation.toJsonObject())
        .put("dashboardFolderPins", JSONArray(dashboardFolderPins.sorted()))
        .put("dashboardPinnedOrder", JSONArray(dashboardPinnedOrder))
        .put("dashboardActivity", dashboardActivityJson?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject())

private fun JSONObject.toBackupPreferences(): VaultBackupPreferences =
    VaultBackupPreferences(
        theme = optString("theme").ifBlank { "auto" },
        themeModeV2 = optString("themeModeV2").takeIf { it.isNotBlank() },
        workspace = optString("workspace").ifBlank { "islamic_corpus" },
        accentColor = optString("accentColor").ifBlank { "#5B8DEF" },
        fontSize = optString("fontSize").ifBlank { "medium" },
        dashboardFontSize = optString("dashboardFontSize").ifBlank { optString("fontSize").ifBlank { "medium" } },
        noteFontSize = optString("noteFontSize").ifBlank { optString("fontSize").ifBlank { "medium" } },
        notePreview = optString("notePreview").ifBlank { "off" },
        defaultNoteView = optString("defaultNoteView").ifBlank { "reading" },
        autoTagSuggestions = optBoolean("autoTagSuggestions", true),
        securityLockEnabled = optBoolean("securityLockEnabled", false),
        securityLockTimeoutMs = optLong("securityLockTimeoutMs", 30_000L).coerceAtLeast(0L),
        quranLastReadSurah = optInt("quranLastReadSurah", 1).coerceAtLeast(1),
        quranLastReadAyah = optInt("quranLastReadAyah", 1).coerceAtLeast(1),
        quranArabicFontPercent = optInt("quranArabicFontPercent", 100).coerceIn(70, 140),
        quranTranslationFontPercent = optInt("quranTranslationFontPercent", 100).coerceIn(80, 130),
        quranTranslationEnabled = optBoolean("quranTranslationEnabled", true),
        quranTranslationSource = QuranTranslationSource
            .fromStoredValue(optString("quranTranslationSource"))
            .storedValue,
        quranTajweedEnabled = optBoolean("quranTajweedEnabled", false),
        quranTafsirSourceId = optInt("quranTafsirSourceId", -1),
        quranAudioReciterId = optInt("quranAudioReciterId", 0).coerceAtLeast(0),
        quranAudioPlaybackSpeed = optDouble("quranAudioPlaybackSpeed", 1.0).toFloat().coerceIn(0.5f, 2f),
        quranBookmarkedVerses = optJSONArray("quranBookmarkedVerses").toStringSet(),
        quranRecentLocations = optJSONArray("quranRecentLocations").toQuranRecentLocations(),
        quranMemorizationRecords = optJSONArray("quranMemorizationRecords").toMemorizationRecords(),
        quranMemorizationAttempts = optJSONArray("quranMemorizationAttempts").toMemorizationAttempts(),
        quranSurahMemorizationAttempts = optJSONArray("quranSurahMemorizationAttempts").toSurahMemorizationAttempts(),
        expandedFolderIds = optJSONArray("expandedFolderIds").toStringSet(),
        libraryViewMode = optString("libraryViewMode").takeIf { it in setOf("list", "grid", "icons") } ?: "list",
        libraryViewModesByLocation = optJSONObject("libraryViewModesByLocation").toStringMap(
            allowedValues = setOf("list", "grid", "icons"),
        ),
        dashboardFolderPins = if (has("dashboardFolderPins")) optJSONArray("dashboardFolderPins").toStringSet() else null,
        dashboardPinnedOrder = if (has("dashboardPinnedOrder")) optJSONArray("dashboardPinnedOrder").toStringList() else null,
        dashboardActivity = if (has("dashboardActivity")) {
            optJSONObject("dashboardActivity")?.takeIf { it.length() > 0 }?.toString()
                ?: optString("dashboardActivity").takeIf { it.isNotBlank() && it != "{}" }
        } else null,
    )

private fun List<QuranRecentLocation>.toJsonArray(): JSONArray =
    JSONArray(
        map {
            JSONObject()
                .put("surahNumber", it.surahNumber)
                .put("ayahNumber", it.ayahNumber)
                .put("lastReadAt", it.lastReadAt)
        },
    )

private fun JSONArray?.toQuranRecentLocations(): List<QuranRecentLocation> {
    val array = this ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val surahNumber = item.optInt("surahNumber", 0)
            val ayahNumber = item.optInt("ayahNumber", 0)
            if (surahNumber <= 0 || ayahNumber <= 0) continue
            add(
                QuranRecentLocation(
                    surahNumber = surahNumber,
                    ayahNumber = ayahNumber,
                    lastReadAt = item.optLong("lastReadAt", 0L).coerceAtLeast(0L),
                ),
            )
        }
    }.sortedByDescending { it.lastReadAt }.take(5)
}

private fun List<MemorizationRecord>.toMemorizationJsonArray(): JSONArray =
    JSONArray(
        map {
            JSONObject()
                .put("verseKey", it.verseKey)
                .put("surahNumber", it.surahNumber)
                .put("ayahNumber", it.ayahNumber)
                .put("startedAt", it.startedAt)
                .put("lastReviewedAt", it.lastReviewedAt)
                .put("reviewCount", it.reviewCount)
                .put("memorizedAt", it.memorizedAt ?: JSONObject.NULL)
                .put("isRevision", it.isRevision)
                .put("isWeak", it.isWeak)
                .put("updatedAt", it.updatedAt)
                .put("isNeedsRevision", it.isNeedsRevision)
                .put("isIncorrect", it.isIncorrect)
                .put("isMemorising", it.isMemorising)
        },
    )

private fun List<QuranMemorizationSavedAttempt>.toMemorizationAttemptJsonArray(): JSONArray =
    JSONArray(
        sortedByDescending { it.timestampMs }
            .take(50)
            .map { JSONObject(it.toAttemptPreferenceEntry()) },
    )

private fun List<QuranSurahMemorizationSavedAttempt>.toSurahMemorizationAttemptJsonArray(): JSONArray =
    JSONArray(
        sortedByDescending { it.timestampMs }
            .take(50)
            .map { JSONObject(it.toSurahAttemptPreferenceEntry()) },
    )

private fun Map<String, String>.toJsonObject(): JSONObject =
    JSONObject().also { json ->
        entries.sortedBy { it.key }.forEach { (key, value) ->
            json.put(key, value)
        }
    }

private fun JSONObject?.toStringMap(allowedValues: Set<String>): Map<String, String> {
    val json = this ?: return emptyMap()
    return buildMap {
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = json.optString(key)
            if (key.isNotBlank() && value in allowedValues) {
                put(key, value)
            }
        }
    }
}

private fun JSONArray?.toMemorizationRecords(): List<MemorizationRecord> {
    val array = this ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val surahNumber = item.optInt("surahNumber", 0)
            val ayahNumber = item.optInt("ayahNumber", 0)
            val verseKey = item.optString("verseKey").ifBlank { "$surahNumber:$ayahNumber" }
            if (surahNumber <= 0 || ayahNumber <= 0 || !verseKey.contains(':')) continue
            add(
                MemorizationRecord(
                    verseKey = verseKey,
                    surahNumber = surahNumber,
                    ayahNumber = ayahNumber,
                    startedAt = item.optLong("startedAt", 0L).coerceAtLeast(0L),
                    lastReviewedAt = item.optLong("lastReviewedAt", 0L).coerceAtLeast(0L),
                    reviewCount = item.optInt("reviewCount", 0).coerceAtLeast(0),
                    memorizedAt = if (item.isNull("memorizedAt")) null else item.optLong("memorizedAt", 0L).takeIf { it > 0L },
                    isRevision = item.optBoolean("isRevision", false),
                    isWeak = item.optBoolean("isWeak", false),
                    updatedAt = item.optLong("updatedAt", 0L).coerceAtLeast(0L),
                    isNeedsRevision = item.optBoolean("isNeedsRevision", false),
                    isIncorrect = item.optBoolean("isIncorrect", false),
                    isMemorising = item.optBoolean("isMemorising", true),
                ),
            )
        }
    }.sortedByDescending { it.updatedAt }
}

private fun JSONArray?.toMemorizationAttempts(): List<QuranMemorizationSavedAttempt> {
    val array = this ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val attempt = item.toString().toQuranMemorizationSavedAttemptOrNull() ?: continue
            add(attempt)
        }
    }.sortedByDescending { it.timestampMs }.take(50)
}

private fun JSONArray?.toSurahMemorizationAttempts(): List<QuranSurahMemorizationSavedAttempt> {
    val array = this ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val attempt = item.toString().toQuranSurahMemorizationSavedAttemptOrNull() ?: continue
            add(attempt)
        }
    }.sortedByDescending { it.timestampMs }.take(50)
}

private fun ZipOutputStream.writeJson(name: String, json: Any) {
    putNextEntry(ZipEntry(name))
    write(json.toString().toByteArray(Charsets.UTF_8))
    closeEntry()
}

private fun AttachmentEntity.backupFileEntry(): String = "files/$id"

private fun AttachmentEntity.toBackupJson(): JSONObject =
    toJson().also { json ->
        json.put("fileEntry", backupFileEntryIfAvailable(id, localPath))
    }

internal fun backupFileEntryIfAvailable(id: String, localPath: String): String {
    val file = File(localPath)
    return if (file.exists() && file.isFile) "files/$id" else ""
}

internal fun FolderEntity.toBackupJsonObject(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("parentId", parentId)
        .put("name", name)
        .put("description", description)
        .put("orderIndex", orderIndex)
        .put("isFavourite", isFavourite)
        .put("mode", mode)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)
        .put("deletedAt", deletedAt)
        .put("colorKey", colorKey)

internal fun CourseEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("title", title)
        .put("rootFolderId", rootFolderId)
        .put("lastOpenedNoteId", lastOpenedNoteId)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)

internal fun CourseConceptCardEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("courseId", courseId)
        .put("term", term)
        .put("arabicTerm", arabicTerm)
        .put("definition", definition)
        .put("details", details)
        .put("sortOrder", sortOrder)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)

internal fun CourseFolderEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("courseId", courseId)
        .put("title", title)
        .put("sortOrder", sortOrder)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)

internal fun CourseNoteEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("courseId", courseId)
        .put("folderId", folderId)
        .put("title", title)
        .put("body", body)
        .put("sortOrder", sortOrder)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)
        .put("lastOpenedAt", lastOpenedAt)

internal fun CourseStickyNoteEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("courseId", courseId)
        .put("text", text)
        .put("sortOrder", sortOrder)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)

internal fun FolderStickyNoteEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("folderId", folderId)
        .put("text", text)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)

internal fun NotebookStickyNoteEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("text", text)
        .put("colorPreset", colorPreset)
        .put("isProminent", isProminent)
        .put("sortOrder", sortOrder)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)

internal fun NoteEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("folderId", folderId)
        .put("parentNoteId", parentNoteId)
        .put("title", title)
        .put("bodyPlainText", bodyPlainText)
        .put("isPinned", isPinned)
        .put("isFolderPinned", isFolderPinned)
        .put("isFavourite", isFavourite)
        .put("orderIndex", orderIndex)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)
        .put("deletedAt", deletedAt)

internal fun BlockEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("noteId", noteId)
        .put("type", type)
        .put("content", content)
        .put("orderIndex", orderIndex)

internal fun NoteTableEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("noteId", noteId)
        .put("rowCount", rowCount)
        .put("columnCount", columnCount)
        .put("cellsJson", cellsJson)
        .put("orderIndex", orderIndex)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)

internal fun NoteVersionEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("noteId", noteId)
        .put("title", title)
        .put("bodyPlainText", bodyPlainText)
        .put("richTextJson", richTextJson)
        .put("richHtml", richHtml)
        .put("wordCount", wordCount)
        .put("characterCount", characterCount)
        .put("createdAt", createdAt)

internal fun PdfReadingProgressEntity.toJson(): JSONObject =
    JSONObject()
        .put("attachmentId", attachmentId)
        .put("pageIndex", pageIndex)
        .put("pageCount", pageCount)
        .put("progressPercent", progressPercent)
        .put("lastOpenedAt", lastOpenedAt)
        .put("updatedAt", updatedAt)

internal fun PdfAnnotationEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("attachmentId", attachmentId)
        .put("libraryFolderId", libraryFolderId)
        .put("pageIndex", pageIndex)
        .put("left", left)
        .put("top", top)
        .put("right", right)
        .put("bottom", bottom)
        .put("color", color)
        .put("noteText", noteText)
        .put("selectedText", selectedText)
        .put("annotationType", annotationType)
        .put("textSize", textSize)
        .put("backgroundColor", backgroundColor)
        .put("displayTitle", displayTitle)
        .put("displayFolderId", displayFolderId)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)

internal fun PdfAnnotationSegmentEntity.toJson(): JSONObject =
    JSONObject()
        .put("annotationId", annotationId)
        .put("orderIndex", orderIndex)
        .put("pageIndex", pageIndex)
        .put("left", left)
        .put("top", top)
        .put("right", right)
        .put("bottom", bottom)

internal fun TagEntity.toJson(): JSONObject =
    JSONObject().put("name", name)

internal fun NoteTagCrossRef.toJson(): JSONObject =
    JSONObject()
        .put("noteId", noteId)
        .put("tagName", tagName)

internal fun SourceBacklinkEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("noteId", noteId)
        .put("attachmentId", attachmentId)
        .put("annotationId", annotationId)
        .put("pageIndex", pageIndex)
        .put("left", left)
        .put("top", top)
        .put("right", right)
        .put("bottom", bottom)
        .put("createdAt", createdAt)

internal fun KnowledgeTagEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("name", name)
        .put("createdAt", createdAt)

internal fun KnowledgeTagLinkEntity.toJson(): JSONObject =
    JSONObject()
        .put("tagId", tagId)
        .put("targetType", targetType)
        .put("targetId", targetId)
        .put("createdAt", createdAt)

internal fun AttachmentEntity.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("noteId", noteId)
        .put("libraryFolderId", libraryFolderId)
        .put("fileName", fileName)
        .put("mimeType", mimeType)
        .put("sizeBytes", sizeBytes)
        .put("localPath", localPath)
        .put("remoteUrl", remoteUrl)
        .put("isPinned", isPinned)
        .put("createdAt", createdAt)
        .put("deletedAt", deletedAt)
        .put("orderIndex", orderIndex)

internal fun JSONObject.toBackupFolderEntity(): FolderEntity =
    FolderEntity(
        id = getString("id"),
        parentId = optNullableString("parentId"),
        name = getString("name"),
        description = optNullableString("description"),
        orderIndex = getInt("orderIndex"),
        isFavourite = getBoolean("isFavourite"),
        mode = optString("mode").ifBlank { "study" },
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
        deletedAt = optNullableLong("deletedAt"),
        colorKey = normalizeFolderColorKey(optNullableString("colorKey")),
    )

private fun JSONObject.toCourseEntity(): CourseEntity =
    CourseEntity(
        id = getString("id"),
        title = getString("title").ifBlank { "Untitled course" },
        rootFolderId = optNullableString("rootFolderId"),
        lastOpenedNoteId = optNullableString("lastOpenedNoteId"),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
    )

private fun JSONObject.toCourseConceptCardEntity(): CourseConceptCardEntity =
    CourseConceptCardEntity(
        id = getString("id"),
        courseId = getString("courseId"),
        term = getString("term").trim(),
        arabicTerm = optNullableString("arabicTerm")?.trim()?.takeIf { it.isNotBlank() },
        definition = optString("definition").trim(),
        details = optNullableString("details")?.trim()?.takeIf { it.isNotBlank() },
        sortOrder = optInt("sortOrder", 0),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
    )

private fun JSONObject.toCourseFolderEntity(): CourseFolderEntity =
    CourseFolderEntity(
        id = getString("id"),
        courseId = getString("courseId"),
        title = getString("title").ifBlank { "Untitled folder" },
        sortOrder = optInt("sortOrder", 0),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
    )

private fun JSONObject.toCourseNoteEntity(): CourseNoteEntity =
    CourseNoteEntity(
        id = getString("id"),
        courseId = getString("courseId"),
        folderId = getString("folderId"),
        title = getString("title").ifBlank { "Untitled note" },
        body = optString("body"),
        sortOrder = optInt("sortOrder", 0),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
        lastOpenedAt = optNullableLong("lastOpenedAt"),
    )

private fun JSONObject.toCourseStickyNoteEntity(): CourseStickyNoteEntity =
    CourseStickyNoteEntity(
        id = getString("id"),
        courseId = getString("courseId"),
        text = getString("text").trim(),
        sortOrder = optInt("sortOrder", 0),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
    )

private fun JSONObject.toFolderStickyNoteEntity(): FolderStickyNoteEntity =
    FolderStickyNoteEntity(
        id = getString("id"),
        folderId = getString("folderId"),
        text = getString("text"),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
    )

internal fun JSONObject.toNotebookStickyNoteEntity(): NotebookStickyNoteEntity =
    NotebookStickyNoteEntity(
        id = getString("id"),
        text = getString("text"),
        colorPreset = optString("colorPreset", "yellow"),
        isProminent = optBoolean("isProminent", false),
        sortOrder = optInt("sortOrder", 0),
        createdAt = optLong("createdAt", System.currentTimeMillis()),
        updatedAt = optLong("updatedAt", System.currentTimeMillis()),
    )

internal fun JSONObject.toNoteEntity(): NoteEntity =
    NoteEntity(
        id = getString("id"),
        folderId = optNullableString("folderId"),
        parentNoteId = optNullableString("parentNoteId"),
        title = getString("title"),
        bodyPlainText = getString("bodyPlainText"),
        isPinned = getBoolean("isPinned"),
        isFolderPinned = optBoolean("isFolderPinned", false),
        isFavourite = getBoolean("isFavourite"),
        orderIndex = optInt("orderIndex", 0),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
        deletedAt = optNullableLong("deletedAt"),
    )

/** Same typed legacy codecs, but no full-array relationship cleanup or replacement of unrelated rows. */
internal fun normalizedGraphRestoreRow(group: String, row: JSONObject, attachmentPath: String? = null): JSONObject = when (group) {
    "folders.json" -> row.toBackupFolderEntity().toBackupJsonObject()
    "notes.json" -> row.toNoteEntity().toJson()
    "blocks.json" -> row.toBlockEntity().toJson()
    "tags.json" -> row.toTagEntity().toJson()
    "note_tags.json" -> row.toNoteTagCrossRef().toJson()
    "note_tables.json" -> row.toNoteTableEntity().toJson()
    "note_versions.json" -> row.toNoteVersionEntity().toJson()
    "folder_sticky_notes.json" -> row.toFolderStickyNoteEntity().toJson()
    "courses.json" -> row.toCourseEntity().toJson()
    "course_concept_cards.json" -> row.toCourseConceptCardEntity().toJson()
    "course_folders.json" -> row.toCourseFolderEntity().toJson()
    "course_notes.json" -> row.toCourseNoteEntity().toJson()
    "course_sticky_notes.json" -> row.toCourseStickyNoteEntity().toJson()
    "notebook_sticky_notes.json" -> row.toNotebookStickyNoteEntity().toJson()
    "pdf_reading_progress.json" -> row.toPdfReadingProgressEntity().toJson()
    "pdf_annotations.json" -> row.toPdfAnnotationEntity().toJson()
    "pdf_annotation_geometry.json" -> (row.toPdfAnnotationSegmentEntityOrNull() ?: error("Invalid annotation geometry.")).toJson()
    "source_backlinks.json" -> row.toSourceBacklinkEntity().toJson()
    "knowledge_tags.json" -> row.toKnowledgeTagEntity().toJson()
    "knowledge_tag_links.json" -> row.toKnowledgeTagLinkEntity().toJson()
    "attachments.json" -> {
        val isLive = isLiveBackupAttachment(row)
        val isMeta = isMetadataOnlyAttachment(row)
        val localPath = attachmentPath ?: if (!isLive || isMeta) row.optString("localPath", "") else error("Attachment requires a verified local binary/path.")
        AttachmentEntity(
            id = row.getString("id"), noteId = row.optString("noteId"), libraryFolderId = row.optNullableString("libraryFolderId"),
            fileName = row.getString("fileName"), mimeType = row.getString("mimeType"), sizeBytes = row.getLong("sizeBytes"),
            localPath = localPath, remoteUrl = row.optNullableString("remoteUrl"),
            isPinned = row.optBoolean("isPinned", false), createdAt = row.getLong("createdAt"),
            deletedAt = row.optNullableLong("deletedAt"), orderIndex = row.optInt("orderIndex", 0),
        ).toJson()
    }
    else -> error("Unsupported Restore record group.")
}.also { check(IncrementalBackupFormat.key(group, it) == IncrementalBackupFormat.key(group, row)) }

private fun JSONObject.toPdfReadingProgressEntity(): PdfReadingProgressEntity =
    PdfReadingProgressEntity(
        attachmentId = getString("attachmentId"),
        pageIndex = getInt("pageIndex"),
        pageCount = getInt("pageCount"),
        progressPercent = optDouble("progressPercent", 0.0).toFloat().coerceIn(0f, 1f),
        lastOpenedAt = getLong("lastOpenedAt"),
        updatedAt = getLong("updatedAt"),
    )

private fun JSONObject.toPdfAnnotationEntity(): PdfAnnotationEntity =
    PdfAnnotationEntity(
        id = getString("id"),
        attachmentId = getString("attachmentId"),
        libraryFolderId = optNullableString("libraryFolderId"),
        pageIndex = getInt("pageIndex").coerceAtLeast(0),
        left = optDouble("left", 0.0).toFloat(),
        top = optDouble("top", 0.0).toFloat(),
        right = optDouble("right", 0.0).toFloat(),
        bottom = optDouble("bottom", 0.0).toFloat(),
        color = optString("color").sanitizedPdfAnnotationColor(defaultColor = "yellow"),
        noteText = optNullableString("noteText"),
        selectedText = optNullableString("selectedText"),
        annotationType = when (optString("annotationType", PdfAnnotationEntity.TYPE_HIGHLIGHT)) {
            PdfAnnotationEntity.TYPE_HIGHLIGHT,
            PdfAnnotationEntity.TYPE_TEXT_BOX,
            PdfAnnotationEntity.TYPE_PAGE_NOTE,
            -> optString("annotationType")
            else -> PdfAnnotationEntity.TYPE_HIGHLIGHT
        },
        textSize = optDouble("textSize", 16.0).toFloat().coerceIn(10f, 36f),
        backgroundColor = optString("backgroundColor", PdfAnnotationEntity.BACKGROUND_NONE).sanitizedPdfTextBoxBackground(),
        displayTitle = optNullableString("displayTitle"),
        displayFolderId = optNullableString("displayFolderId") ?: optNullableString("libraryFolderId"),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
    )

private fun JSONObject.toPdfAnnotationSegmentEntityOrNull(): PdfAnnotationSegmentEntity? =
    runCatching {
        PdfAnnotationSegmentEntity(
            annotationId = getString("annotationId"),
            orderIndex = getInt("orderIndex"),
            pageIndex = getInt("pageIndex"),
            left = getDouble("left").toFloat(),
            top = getDouble("top").toFloat(),
            right = getDouble("right").toFloat(),
            bottom = getDouble("bottom").toFloat(),
        )
    }.getOrNull()?.takeIf { it.isValidPdfAnnotationSegment() }

internal fun JSONObject.toSourceBacklinkEntity(): SourceBacklinkEntity =
    SourceBacklinkEntity(
        id = getString("id"),
        noteId = getString("noteId"),
        attachmentId = getString("attachmentId"),
        annotationId = optNullableString("annotationId"),
        pageIndex = getInt("pageIndex").coerceAtLeast(0),
        left = optNullableFloat("left"),
        top = optNullableFloat("top"),
        right = optNullableFloat("right"),
        bottom = optNullableFloat("bottom"),
        createdAt = getLong("createdAt"),
    )

private fun JSONObject.toKnowledgeTagEntity(): KnowledgeTagEntity =
    KnowledgeTagEntity(
        id = getString("id"),
        name = getString("name").trim(),
        createdAt = getLong("createdAt"),
    )

private fun JSONObject.toKnowledgeTagLinkEntity(): KnowledgeTagLinkEntity =
    KnowledgeTagLinkEntity(
        tagId = getString("tagId"),
        targetType = getString("targetType"),
        targetId = getString("targetId"),
        createdAt = getLong("createdAt"),
    )

internal fun JSONObject.toBlockEntity(): BlockEntity =
    BlockEntity(
        id = getString("id"),
        noteId = getString("noteId"),
        type = getString("type"),
        content = getString("content"),
        orderIndex = getInt("orderIndex"),
    )

private fun JSONObject.toNoteTableEntity(): NoteTableEntity =
    NoteTableEntity(
        id = getString("id"),
        noteId = getString("noteId"),
        rowCount = getInt("rowCount").coerceIn(1, 10),
        columnCount = getInt("columnCount").coerceIn(1, 10),
        cellsJson = getString("cellsJson")
            .toCellsArray(getInt("rowCount").coerceIn(1, 10), getInt("columnCount").coerceIn(1, 10))
            .toString(),
        orderIndex = getInt("orderIndex"),
        createdAt = getLong("createdAt"),
        updatedAt = getLong("updatedAt"),
    )

private fun JSONObject.toNoteVersionEntity(): NoteVersionEntity =
    NoteVersionEntity(
        id = getString("id"),
        noteId = getString("noteId"),
        title = optString("title").ifBlank { "Untitled note" },
        bodyPlainText = optString("bodyPlainText"),
        richTextJson = optNullableString("richTextJson"),
        richHtml = optNullableString("richHtml"),
        wordCount = optInt("wordCount", optString("bodyPlainText").wordCount()),
        characterCount = optInt("characterCount", optString("bodyPlainText").length),
        createdAt = optLong("createdAt", System.currentTimeMillis()),
    )

private fun JSONObject.toTagEntity(): TagEntity =
    TagEntity(name = getString("name"))

private fun JSONObject.toNoteTagCrossRef(): NoteTagCrossRef =
    NoteTagCrossRef(
        noteId = getString("noteId"),
        tagName = getString("tagName"),
    )

private fun String.toJsonArray(): JSONArray =
    if (isBlank()) JSONArray() else JSONArray(this)

private fun Map<String, String>.requireJsonArray(name: String): JSONArray =
    get(name)?.toJsonArray() ?: error("Backup is missing $name")

private fun Map<String, String>.optionalJsonArray(name: String): JSONArray =
    get(name)?.toJsonArray() ?: JSONArray()

private fun Map<String, String>.optionalJsonArraySafely(name: String): JSONArray =
    get(name)?.let { encoded -> runCatching { encoded.toJsonArray() }.getOrNull() } ?: JSONArray()

private fun <T> List<T>.toJsonArray(transform: (T) -> JSONObject): JSONArray =
    JSONArray().also { array -> forEach { array.put(transform(it)) } }

private fun <T> JSONArray.mapJson(transform: (JSONObject) -> T): List<T> =
    List(length()) { index -> transform(getJSONObject(index)) }

private fun <T : Any> JSONArray.mapJsonObjectsSafely(transform: (JSONObject) -> T?): List<T> =
    buildList {
        for (index in 0 until length()) {
            optJSONObject(index)?.let(transform)?.let(::add)
        }
    }

private fun PdfAnnotationEntity.hasRestorablePdfAnnotationGeometry(): Boolean =
    when (annotationType) {
        PdfAnnotationEntity.TYPE_HIGHLIGHT,
        PdfAnnotationEntity.TYPE_PAGE_NOTE,
        -> isValidPdfAnnotationRect(left, top, right, bottom)
        PdfAnnotationEntity.TYPE_TEXT_BOX -> isCompatibilityPreservedPdfTextBox()
        else -> false
    }

private const val PDF_ANNOTATION_GEOMETRY_FILE = "pdf_annotation_geometry.json"

private fun JSONArray?.toStringSet(): Set<String> {
    val array = this ?: return emptySet()
    return buildSet {
        for (index in 0 until array.length()) {
            array.optString(index).takeIf { it.isNotBlank() }?.let(::add)
        }
    }
}

private fun JSONArray?.toStringList(): List<String> {
    val array = this ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.optString(index)
            if (item.isNotBlank()) {
                add(item)
            }
        }
    }
}

private fun JSONObject.optNullableString(name: String): String? =
    if (isNull(name)) null else optString(name)

private fun JSONObject.optNullableLong(name: String): Long? =
    if (!has(name) || isNull(name)) null else optLong(name)

private fun JSONObject.optNullableFloat(name: String): Float? =
    if (!has(name) || isNull(name)) null else optDouble(name).toFloat()

internal fun JSONArray.unavailableAttachmentFileIds(restoredFileIds: Set<String>): Set<String> =
    unavailableAttachmentFileIds(
        mapJson { attachment ->
            AttachmentFileRestoreMetadata(
                id = attachment.getString("id"),
                fileEntry = attachment.optString("fileEntry"),
                hasFileEntryField = attachment.has("fileEntry"),
            )
        },
        restoredFileIds,
    )

internal data class AttachmentFileRestoreMetadata(
    val id: String,
    val fileEntry: String,
    val hasFileEntryField: Boolean,
)

internal fun unavailableAttachmentFileIds(
    attachments: List<AttachmentFileRestoreMetadata>,
    restoredFileIds: Set<String>,
): Set<String> =
    buildSet {
        attachments.forEach { attachment ->
            validateAttachmentEntryName(attachment.id)
            val isKnownMissingAtBackupTime = attachment.hasFileEntryField && attachment.fileEntry.isBlank()
            val isClaimedButNotRestored = attachment.fileEntry.isNotBlank() && attachment.id !in restoredFileIds
            val isOldMetadataWithoutRestoredFile = !attachment.hasFileEntryField && attachment.id !in restoredFileIds
            if (isKnownMissingAtBackupTime || isClaimedButNotRestored || isOldMetadataWithoutRestoredFile) {
                add(attachment.id)
            }
        }
    }

internal fun missingClaimedAttachmentFileIds(
    claimedFileIds: Set<String>,
    restoredFileIds: Set<String>,
): Set<String> = claimedFileIds - restoredFileIds

private fun String.sanitizeBackupFileName(): String =
    replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()

private fun String.wordCount(): Int =
    trim()
        .takeIf { it.isNotBlank() }
        ?.split(Regex("\\s+"))
        ?.count { it.isNotBlank() }
        ?: 0

private fun String.toCellsArray(rows: Int, columns: Int): JSONArray {
    val parsed = JSONArray(this)
    return JSONArray().also { outer ->
        repeat(rows) { row ->
            val parsedRow = parsed.optJSONArray(row)
            outer.put(JSONArray().also { inner ->
                repeat(columns) { column ->
                    inner.put(parsedRow?.optString(column).orEmpty())
                }
            })
        }
    }
}
