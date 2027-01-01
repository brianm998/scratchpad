package scratchpad.desktop.ui.edit

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import scratchpad.desktop.AppState
import scratchpad.shared.attach.Attachment

/**
 * The icons of an item's attachments; double-click or "Open" opens, "Copy" puts
 * that one file on the clipboard, "Delete" asks first.
 */
@Composable
fun AttachmentStrip(app: AppState, itemId: Long, modifier: Modifier = Modifier) {
    val flow = remember(itemId) { app.observeAttachments(itemId) }
    val attachments by flow.collectAsState(remember(itemId) { app.attachmentsOf(itemId) })
    var pendingDelete by remember { mutableStateOf<Attachment?>(null) }
    Row(modifier.testTag("attachment-slot"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        attachments.forEach { a ->
            val file = app.attachmentFile(a)
            ContextMenuArea(items = {
                listOf(
                    ContextMenuItem("Open") { app.openAttachment(a) },
                    ContextMenuItem("Copy") { app.attachmentCopy.copy(a) },
                    ContextMenuItem("Move to note…") { app.attachmentMove.request(a) },
                    ContextMenuItem("Delete") { pendingDelete = a },
                )
            }) {
                AttachmentIcon(
                    a, file, onOpen = { app.openAttachment(a) },
                    modifier = Modifier.attachmentDragSource(file),
                )
            }
        }
    }
    val moving by app.attachmentMove.pending.collectAsState()
    moving?.takeIf { it.itemId == itemId }?.let {
        val targets = remember(it) { app.attachmentMove.targets() }
        MoveAttachmentDialog(targets, app.attachmentMove::confirm, app.attachmentMove::cancel)
    }
    val moveError by app.attachmentMove.error.collectAsState()
    moveError?.let { msg ->
        AlertDialog(
            onDismissRequest = app.attachmentMove::dismissError,
            title = { Text("Move failed") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(app.attachmentMove::dismissError, Modifier.testTag("move-error-ok")) { Text("OK") }
            },
        )
    }
    pendingDelete?.let { a ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete attachment?") },
            text = { Text("Delete \"${a.originalName}\" and its stored copy?") },
            confirmButton = {
                TextButton(
                    onClick = { pendingDelete = null; app.deleteAttachment(a.id) },
                    modifier = Modifier.testTag("attachment-delete-confirm"),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton({ pendingDelete = null }, Modifier.testTag("attachment-delete-cancel")) { Text("Cancel") }
            },
        )
    }
}
