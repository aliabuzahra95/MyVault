package com.myvault.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.OutputStream
import java.text.Normalizer
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class NoteExportFormat(val extension: String, val mimeType: String) {
    Text("txt", "text/plain"),
    Pdf("pdf", "application/pdf"),
}

data class StagedExport(val file: File, val name: String, val mimeType: String) {
    suspend fun save(context: Context, destination: Uri) = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(destination, "wt")?.use { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            } ?: error("Unable to open the selected save location.")
        } catch (failure: Exception) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, destination) }
            throw failure
        }
    }
}

internal data class ExportEntry(
    val name: String,
    val mimeType: String,
    val write: (OutputStream) -> Unit,
)

internal fun stageSelectionExport(
    cacheDir: File,
    archiveName: String,
    entries: List<ExportEntry>,
): StagedExport {
    require(entries.isNotEmpty())
    val file = File.createTempFile("selection-export-", ".tmp", cacheDir)
    val names = ExportNames()
    try {
        if (entries.size == 1) {
            val entry = entries.single()
            file.outputStream().buffered().use(entry.write)
            return StagedExport(file, names.unique(entry.name), entry.mimeType)
        }

        ZipOutputStream(file.outputStream().buffered(), Charsets.UTF_8).use { zip ->
            entries.forEach { entry ->
                zip.putNextEntry(ZipEntry(names.unique(entry.name)))
                entry.write(zip)
                zip.closeEntry()
            }
        }
        return StagedExport(file, archiveName, "application/zip")
    } catch (failure: Throwable) {
        file.delete()
        throw failure
    }
}

internal class ExportNames {
    private val used = mutableSetOf<String>()

    fun unique(name: String): String {
        val clean = sanitizeAttachmentFileName(name)
            .filterNot { it.isISOControl() }
            .trim(' ', '.')
            .ifBlank { "MyVault" }
        val extension = clean.substringAfterLast('.', "").takeIf {
            it.length in 1..16 && it.all(Char::isLetterOrDigit)
        }?.let { ".$it" }.orEmpty()
        val stem = clean.removeSuffix(extension)
        // Bound the UTF-8 byte length for Android and desktop file providers.
        val codePoints = stem.codePointCount(0, stem.length).coerceAtMost(55)
        val shortened = stem.substring(0, stem.offsetByCodePoints(0, codePoints))
        var candidate = shortened + extension
        var copy = 2
        while (!used.add(Normalizer.normalize(candidate, Normalizer.Form.NFC).lowercase(Locale.ROOT))) {
            candidate = "$shortened (${copy++})$extension"
        }
        return candidate
    }
}
