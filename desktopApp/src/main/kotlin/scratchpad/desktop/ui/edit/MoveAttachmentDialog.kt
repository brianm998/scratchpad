package scratchpad.desktop.ui.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import scratchpad.desktop.MoveTarget
import java.text.SimpleDateFormat
import java.util.Date

/** Label of an item in the list; untitled items show their creation time so they can be told apart. */
fun moveTargetLabel(t: MoveTarget): String =
    t.title.ifBlank { "Untitled (created ${SimpleDateFormat("yyyy-MM-dd HH:mm").format(Date(t.createdAt))})" }

/** Picks the item an attachment moves to: a title filter over a scrolling list. */
@Composable
fun MoveAttachmentDialog(targets: List<MoveTarget>, onPick: (Long) -> Unit, onCancel: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val shown = remember(query, targets) {
        val q = query.trim()
        if (q.isEmpty()) targets else targets.filter { moveTargetLabel(it).contains(q, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Move to note…") },
        text = {
            Column {
                OutlinedTextField(
                    query, { query = it }, singleLine = true, label = { Text("Filter by title") },
                    modifier = Modifier.fillMaxWidth().testTag("move-filter"),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp).testTag("move-list")) {
                    items(shown, key = { it.itemId }) { t ->
                        Column(
                            Modifier.fillMaxWidth().clickable { onPick(t.itemId) }.padding(vertical = 6.dp)
                                .testTag("move-target-${t.itemId}"),
                        ) {
                            Text(moveTargetLabel(t))
                            Text(t.projectName)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onCancel, Modifier.testTag("move-cancel")) { Text("Cancel") } },
    )
}
