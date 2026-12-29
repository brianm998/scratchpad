package scratchpad.desktop.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import scratchpad.desktop.ui.fieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import scratchpad.desktop.AppState
import scratchpad.shared.model.Status
import scratchpad.shared.settings.EditingMode

private fun EditingMode.label() = when (this) {
    EditingMode.NATIVE -> "Platform native"
    EditingMode.EMACS -> "Emacs"
    EditingMode.VI -> "Vi"
}

@Composable
fun SettingsScreen(state: AppState, modifier: Modifier = Modifier) {
    val mode by state.editingMode.collectAsState()
    val statuses by state.statuses.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Status?>(null) }
    var deleting by remember { mutableStateOf<Status?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(16.dp).testTag("settings-screen"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        Text("Editing mode", style = MaterialTheme.typography.titleMedium)
        EditingMode.entries.forEach { m ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = mode == m, role = Role.RadioButton) { state.setEditingMode(m) }
                    .testTag("mode-${m.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = mode == m, onClick = null)
                Text(m.label(), modifier = Modifier.padding(start = 8.dp))
            }
        }

        Spacer(Modifier.padding(4.dp))
        FontSettingsSection(state.fonts)

        Spacer(Modifier.padding(4.dp))
        Text("Statuses", style = MaterialTheme.typography.titleMedium)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("settings-error")) }
        statuses.forEach { s ->
            Row(
                Modifier.fillMaxWidth().testTag("status-row-${s.name}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(s.name, modifier = Modifier.weight(1f))
                if (s.builtIn) {
                    Text("🔒", modifier = Modifier.testTag("status-lock-${s.name}"))
                } else {
                    TextButton(onClick = { renaming = s }, modifier = Modifier.testTag("status-rename-${s.name}")) { Text("Rename") }
                    TextButton(
                        onClick = {
                            error = null
                            if (state.statusUsage(s.id) > 0) deleting = s
                            else error = state.deleteStatus(s.id, null)
                        },
                        modifier = Modifier.testTag("status-delete-${s.name}"),
                    ) { Text("Delete") }
                }
            }
        }
        TextButton(onClick = { adding = true }, modifier = Modifier.testTag("status-add")) { Text("Add status") }

        Spacer(Modifier.padding(4.dp))
        Text("Default trailing comment", style = MaterialTheme.typography.titleMedium)
        Text(
            "Appended to the Copy text of every item, unless its project sets its own. Leave empty for none.",
            style = MaterialTheme.typography.bodySmall,
        )
        var defaultComment by remember { mutableStateOf(state.defaultTrailingComment.value) }
        OutlinedTextField(
            colors = fieldColors(),
            value = defaultComment,
            onValueChange = { defaultComment = it; state.setDefaultTrailingComment(it) },
            minLines = 3,
            modifier = Modifier.fillMaxWidth().testTag("default-trailing-comment"),
        )

        Spacer(Modifier.padding(4.dp))
        Text("Data folder", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(state.dataDir?.path ?: "Unknown", modifier = Modifier.weight(1f).testTag("data-folder-path"))
            TextButton(onClick = state::openDataFolder, modifier = Modifier.testTag("data-folder-open")) { Text("Open folder") }
        }
    }

    if (adding) {
        NameDialog("Add status", "", "Add", { adding = false }) { name ->
            state.addStatus(name).also { if (it == null) adding = false }
        }
    }
    renaming?.let { s ->
        NameDialog("Rename status", s.name, "Rename", { renaming = null }) { name ->
            state.renameStatus(s.id, name).also { if (it == null) renaming = null }
        }
    }
    deleting?.let { s ->
        val targets = statuses.filter { it.id != s.id }
        var target by remember(s.id) { mutableStateOf(targets.firstOrNull { it.name == Status.INITIAL } ?: targets.first()) }
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete status ${s.name}") },
            text = {
                Column {
                    Text("${state.statusUsage(s.id)} items use it. Move them to:")
                    targets.forEach { t ->
                        Row(
                            Modifier.fillMaxWidth().selectable(selected = target.id == t.id, role = Role.RadioButton) { target = t }
                                .testTag("move-to-${t.name}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = target.id == t.id, onClick = null)
                            Text(t.name, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { error = state.deleteStatus(s.id, target.id); deleting = null },
                    modifier = Modifier.testTag("delete-confirm"),
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

/** Dialog asking for a name; [onSubmit] returns an error message or null on success. */
@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onSubmit: (String) -> String?) {
    var name by remember { mutableStateOf(initial) }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                colors = fieldColors(),
                value = name,
                onValueChange = { name = it; err = null },
                singleLine = true,
                isError = err != null,
                supportingText = err?.let { { Text(it, modifier = Modifier.testTag("name-dialog-error")) } },
                modifier = Modifier.testTag("name-dialog-field"),
            )
        },
        confirmButton = {
            TextButton(onClick = { err = onSubmit(name) }, modifier = Modifier.testTag("name-dialog-confirm")) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
