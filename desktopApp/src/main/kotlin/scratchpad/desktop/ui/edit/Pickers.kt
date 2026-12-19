package scratchpad.desktop.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import scratchpad.desktop.ui.PriorityColors
import scratchpad.shared.model.Priority
import scratchpad.shared.model.Project
import scratchpad.shared.model.Status

/** A dropdown button: [options] (key, label) plus an optional trailing [extra] action. */
@Composable
private fun Picker(
    tag: String,
    selectedLabel: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    extraLabel: String?,
    onExtra: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable (String) -> Unit = {},
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.testTag(tag)) { Text(selectedLabel) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (key, label) ->
                DropdownMenuItem(
                    text = { Row(verticalAlignment = Alignment.CenterVertically) { leading(key); Text(label) } },
                    onClick = { open = false; onSelect(key) },
                    modifier = Modifier.testTag("$tag-option-$key"),
                )
            }
            if (extraLabel != null) {
                DropdownMenuItem(
                    text = { Text(extraLabel) },
                    onClick = { open = false; onExtra() },
                    modifier = Modifier.testTag("$tag-new"),
                )
            }
        }
    }
}

@Composable
fun ProjectPicker(projects: List<Project>, selectedId: Long, onSelect: (Long) -> Unit, onNew: () -> Unit) =
    Picker(
        "project-picker",
        projects.firstOrNull { it.id == selectedId }?.name ?: "Project",
        projects.map { it.id.toString() to it.name },
        { onSelect(it.toLong()) },
        "New project…",
        onNew,
    )

@Composable
fun StatusPicker(statuses: List<Status>, selectedId: Long, onSelect: (Long) -> Unit, onNew: () -> Unit) =
    Picker(
        "status-picker",
        statuses.firstOrNull { it.id == selectedId }?.name ?: "Status",
        statuses.map { it.id.toString() to it.name },
        { onSelect(it.toLong()) },
        "New status…",
        onNew,
    )

@Composable
fun PriorityPicker(selected: Priority, onSelect: (Priority) -> Unit) = Picker(
    "priority-picker",
    selected.label(),
    Priority.entries.sortedBy { it.rank }.map { it.name to it.label() },
    { onSelect(Priority.valueOf(it)) },
    null,
    {},
    leading = { key ->
        Box(Modifier.size(10.dp).clip(CircleShape).background(PriorityColors.of(Priority.valueOf(key))))
        Box(Modifier.width(8.dp))
    },
)

fun Priority.label() = name.lowercase().replaceFirstChar { it.uppercase() }
