package scratchpad.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import scratchpad.desktop.ui.fieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import scratchpad.desktop.AppState
import scratchpad.desktop.ui.search.SearchBox

private val isMac = System.getProperty("os.name").lowercase().contains("mac")

@Composable
fun ProjectPane(state: AppState, modifier: Modifier = Modifier) {
    val projects by state.projects.collectAsState()
    val selection by state.selection.collectAsState()
    var creating by remember { mutableStateOf(false) }
    Column(modifier) {
        SearchBox(state, Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxWidth()) {
            item(key = "new-project") {
                if (creating) {
                    NewProjectField(state, onDone = { creating = false })
                } else {
                    Text(
                        "+ New project",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().padding(12.dp).pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown()
                                creating = true
                            }
                        },
                    )
                }
            }
            items(projects, key = { it.project.id }) { summary ->
                val id = summary.project.id
                val selected = id in selection.ids
                // The "+" sits outside the inner row, whose handlers react to every press inside it.
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f)
                            .pointerInput(id) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    val m = currentEvent.keyboardModifiers
                                    state.clickProject(
                                        id,
                                        toggle = if (isMac) m.isMetaPressed else m.isCtrlPressed,
                                        range = m.isShiftPressed,
                                    )
                                }
                            }
                            .pointerInput(id) {
                                detectTapGestures(onDoubleTap = { state.showList() })
                            }
                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                            .testTag("project-$id"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(summary.project.name, modifier = Modifier.weight(1f))
                        Text(summary.itemCount.toString(), maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp).testTag("project-count-$id"))
                    }
                    NewItemButton(state, id, summary.project.name)
                }
            }
        }
    }
}

/** A compact "+" that keeps the row's height; a default IconButton would make it grow. */
@Composable
private fun NewItemButton(state: AppState, projectId: Long, projectName: String) {
    Box(
        Modifier.padding(end = 8.dp).size(24.dp).clip(CircleShape)
            .clickable(role = Role.Button) {
                if (projectId !in state.selection.value.ids) {
                    state.clickProject(projectId, toggle = false, range = false)
                }
                state.newItem(projectId)
            }
            .testTag("project-new-item-$projectId"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = "New item in $projectName",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun NewProjectField(state: AppState, onDone: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val error by state.newProjectError.collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.padding(8.dp)) {
        OutlinedTextField(
            colors = fieldColors(),
            value = text,
            onValueChange = { text = it; state.clearNewProjectError() },
            singleLine = true,
            placeholder = { Text("Project name") },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("new-project-field")
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.Enter, Key.NumPadEnter -> {
                            if (state.createProject(text)) onDone()
                            true
                        }
                        Key.Escape -> {
                            state.clearNewProjectError()
                            onDone()
                            true
                        }
                        else -> false
                    }
                },
        )
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}
