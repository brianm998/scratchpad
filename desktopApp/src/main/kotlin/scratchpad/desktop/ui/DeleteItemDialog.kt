package scratchpad.desktop.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import scratchpad.desktop.PendingItemDeletion

/** Asks before an item (and its attachments) is deleted for good. */
@Composable
fun DeleteItemDialog(pending: PendingItemDeletion, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val title = pending.title.ifBlank { "Untitled" }
    val n = pending.attachmentCount
    val attachments = if (n > 0) " and its $n attachment${if (n == 1) "" else "s"}" else ""
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Delete item?") },
        text = { Text("Delete \"$title\"$attachments? This cannot be undone.") },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("item-delete-confirm")) { Text("Delete") }
        },
        dismissButton = {
            TextButton(onClick = onCancel, modifier = Modifier.testTag("item-delete-cancel")) { Text("Cancel") }
        },
    )
}
