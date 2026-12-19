package scratchpad.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import scratchpad.desktop.AppState

@Composable
fun TopBar(state: AppState) {
    val statuses by state.statuses.collectAsState()
    val filter by state.filter.collectAsState()
    val canBack by state.canGoBack.collectAsState()
    val canForward by state.canGoForward.collectAsState()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TextButton(onClick = state::goBack, enabled = canBack, modifier = Modifier.testTag("nav-back")) { Text("<") }
        TextButton(onClick = state::goForward, enabled = canForward, modifier = Modifier.testTag("nav-forward")) { Text(">") }
        ChecklistMenu(
            "Status",
            statuses.map { Triple(it.id, it.name, it.id in filter.statusIds) },
            state::toggleStatus,
            "status-filter",
        )
        ChecklistMenu(
            "Priority",
            scratchpad.shared.model.Priority.entries.reversed().map {
                Triple(it, it.name.lowercase().replaceFirstChar { c -> c.uppercase() }, it in filter.priorities)
            },
            state::togglePriority,
            "priority-filter",
        )
        Spacer(Modifier.weight(1f))
        TextButton(onClick = state::openSettings, modifier = Modifier.testTag("settings-button")) { Text("⚙") }
    }
}
