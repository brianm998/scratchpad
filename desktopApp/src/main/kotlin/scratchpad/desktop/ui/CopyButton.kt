package scratchpad.desktop.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay

const val COPIED_FEEDBACK_MILLIS = 1500L

/** Copy button: runs [onCopy], then shows a check mark and "Copied" for about 1.5 s. */
@Composable
fun CopyButton(onCopy: () -> Unit, modifier: Modifier = Modifier, tag: String = "copy-button") {
    var copiedAt by remember { mutableStateOf(0) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copiedAt) {
        if (copiedAt > 0) {
            copied = true
            delay(COPIED_FEEDBACK_MILLIS)
            copied = false
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (copied) {
            Text("Copied", style = MaterialTheme.typography.labelSmall, modifier = Modifier.testTag("$tag-copied"))
        }
        IconButton(
            onClick = { onCopy(); copiedAt++ },
            modifier = Modifier.testTag(tag),
        ) {
            Icon(
                if (copied) Icons.Filled.Check else Icons.Outlined.ContentCopy,
                contentDescription = if (copied) "Copied" else "Copy",
            )
        }
    }
}
