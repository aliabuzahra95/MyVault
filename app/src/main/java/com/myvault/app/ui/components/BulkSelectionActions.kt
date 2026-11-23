package com.myvault.app.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.myvault.app.data.repository.NoteExportFormat
import com.myvault.app.data.repository.StagedExport
import com.myvault.app.ui.screens.PremiumAction
import com.myvault.app.ui.screens.PremiumActionDialog
import com.myvault.app.ui.theme.VaultShapes
import com.myvault.app.ui.theme.VaultThemeTokens
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun BulkSelectionActions(
    selectedIds: List<String>,
    moveTargets: List<Pair<String?, String>>,
    notes: Boolean,
    onMove: suspend (List<String>, String?) -> Unit,
    onDelete: suspend (List<String>) -> Unit,
    onExport: suspend (List<String>, NoteExportFormat) -> StagedExport,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = VaultThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var action by remember { mutableStateOf<SelectionAction?>(null) }
    var actionIds by remember { mutableStateOf(emptyList<String>()) }
    var format by remember { mutableStateOf(NoteExportFormat.Text) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingExport by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    val enabled = !busy && pendingExport == null

    fun perform(failureMessage: String, operation: suspend () -> Unit) {
        if (!enabled) return
        busy = true
        scope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message?.takeIf { failure is IllegalStateException } ?: failureMessage
            } finally {
                busy = false
            }
        }
    }

    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val pending = pendingExport ?: return@rememberLauncherForActivityResult
        pendingExport = null
        val artifact = StagedExport(File(pending[0]), pending[1], pending[2])
        val destination = result.data?.data
        if (destination == null) {
            artifact.file.delete()
        } else {
            busy = true
            scope.launch {
                try {
                    artifact.save(context, destination)
                    Toast.makeText(context, "Export saved.", Toast.LENGTH_SHORT).show()
                    onDone()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = "The export could not be saved. Try a different location."
                } finally {
                    artifact.file.delete()
                    busy = false
                }
            }
        }
    }

    fun export(ids: List<String>, selectedFormat: NoteExportFormat) {
        action = null
        perform("The selected items could not be exported.") {
            val artifact = onExport(ids, selectedFormat)
            try {
                pendingExport = arrayListOf(artifact.file.absolutePath, artifact.name, artifact.mimeType)
                savePicker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = artifact.mimeType
                    putExtra(Intent.EXTRA_TITLE, artifact.name)
                })
            } catch (failure: Exception) {
                pendingExport = null
                artifact.file.delete()
                throw failure
            }
        }
    }

    fun confirmAction(next: SelectionAction) {
        actionIds = selectedIds.toList()
        action = next
    }

    if (selectedIds.isNotEmpty()) Surface(
        modifier = modifier.fillMaxWidth(),
        shape = VaultShapes.sm,
        color = colors.elevated,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (busy) "Working…" else "${selectedIds.size} selected",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = colors.text,
            )
            TextButton(enabled = enabled, onClick = {
                if (notes) {
                    format = NoteExportFormat.Text
                    confirmAction(SelectionAction.Export)
                } else export(selectedIds.toList(), NoteExportFormat.Text)
            }) { Text("Export") }
            TextButton(enabled = enabled, onClick = { confirmAction(SelectionAction.Move) }) { Text("Move") }
            TextButton(enabled = enabled, onClick = { confirmAction(SelectionAction.Delete) }) {
                Text("Delete", color = if (enabled) colors.warning else colors.textMuted)
            }
            IconButton(enabled = enabled, onClick = onDone) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel selection")
            }
        }
    }

    val noun = if (notes) "note" else "file"
    val count = actionIds.size
    val itemCount = "$count $noun" + if (count == 1) "" else "s"
    when (action) {
        SelectionAction.Export -> VaultFormModal(
            title = "Export $itemCount",
            confirmLabel = "Save",
            enabled = enabled,
            onDismiss = { action = null },
            onConfirm = { export(actionIds, format) },
        ) {
            Column {
                NoteExportChoice("TXT", format == NoteExportFormat.Text) { format = NoteExportFormat.Text }
                NoteExportChoice("PDF", format == NoteExportFormat.Pdf) { format = NoteExportFormat.Pdf }
            }
        }

        SelectionAction.Move -> PremiumActionDialog(
            title = "Move $itemCount",
            actions = moveTargets.map { (folderId, name) ->
                PremiumAction(name, Icons.Rounded.Folder) {
                    action = null
                    perform("The selected items could not be moved.") {
                        onMove(actionIds, folderId)
                        Toast.makeText(context, "Moved $itemCount.", Toast.LENGTH_SHORT).show()
                        onDone()
                    }
                }
            },
            onDismiss = { action = null },
        )

        SelectionAction.Delete -> VaultConfirmModal(
            title = "Delete $itemCount?",
            message = if (notes) {
                "The selected notes will move to Recently Deleted."
            } else {
                "The selected files will be removed from Library."
            },
            confirmLabel = "Delete",
            dismissLabel = "Cancel",
            icon = Icons.Rounded.Delete,
            destructive = true,
            onDismiss = { action = null },
            onConfirm = {
                action = null
                perform("The selected items could not be deleted.") {
                    onDelete(actionIds)
                    Toast.makeText(context, "Deleted $itemCount.", Toast.LENGTH_SHORT).show()
                    onDone()
                }
            },
        )

        null -> Unit
    }

    error?.let { message ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Action could not be completed") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}

@Composable
private fun NoteExportChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        TextButton(onClick = onClick) { Text(label) }
    }
}

private enum class SelectionAction { Export, Move, Delete }
