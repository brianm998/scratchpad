package scratchpad.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import scratchpad.desktop.ui.ProjectPane
import scratchpad.desktop.ui.TopBar

@Composable
fun App(state: AppState) {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                TopBar(state)
                HorizontalDivider()
                Row(Modifier.fillMaxSize()) {
                    ProjectPane(state, Modifier.width(260.dp).fillMaxHeight())
                    VerticalDivider()
                    MainPane(state, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun MainPane(state: AppState, modifier: Modifier) {
    val projects by state.projects.collectAsState()
    val selection by state.selection.collectAsState()
    Column(modifier.padding(16.dp)) {
        projects.filter { it.project.id in selection.ids }.forEach {
            Text(it.project.name, style = MaterialTheme.typography.titleMedium)
        }
    }
}
