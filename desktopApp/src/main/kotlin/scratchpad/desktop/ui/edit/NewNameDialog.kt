package scratchpad.desktop.ui.edit

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import scratchpad.desktop.ui.fieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import scratchpad.shared.model.RepositoryException

/** Small dialog asking for a name; [onCreate] throws [RepositoryException] to show an error. */
@Composable
fun NewNameDialog(title: String, onCreate: (String) -> Unit, onDismiss: () -> Unit, tag: String) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun submit() {
        try {
            onCreate(name)
            onDismiss()
        } catch (e: RepositoryException) {
            error = e.message
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                colors = fieldColors(),
                value = name,
                onValueChange = { name = it; error = null },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it, modifier = Modifier.testTag("$tag-error")) } },
                modifier = Modifier.testTag("$tag-field"),
            )
        },
        confirmButton = {
            TextButton(onClick = { submit() }, modifier = Modifier.testTag("$tag-confirm")) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
