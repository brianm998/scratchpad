package scratchpad.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** An extra Share menu entry contributed by a platform (e.g. native macOS share). */
class ShareEntry(val key: String, val label: String, val onClick: () -> Unit)

/** Share icon button opening a menu: "Email…", "Save as Markdown…", then [extraEntries]. */
@Composable
fun ShareButton(
    onEmail: () -> Unit,
    onSaveMarkdown: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = "share-button",
    extraEntries: List<ShareEntry> = emptyList(),
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag(tag)) {
            Icon(Icons.Filled.Share, contentDescription = "Share")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Email…") },
                onClick = { open = false; onEmail() },
                modifier = Modifier.testTag("$tag-email"),
            )
            DropdownMenuItem(
                text = { Text("Save as Markdown…") },
                onClick = { open = false; onSaveMarkdown() },
                modifier = Modifier.testTag("$tag-save"),
            )
            extraEntries.forEach { e ->
                DropdownMenuItem(
                    text = { Text(e.label) },
                    onClick = { open = false; e.onClick() },
                    modifier = Modifier.testTag("$tag-${e.key}"),
                )
            }
        }
    }
}
