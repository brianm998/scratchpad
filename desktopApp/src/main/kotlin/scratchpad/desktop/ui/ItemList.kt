package scratchpad.desktop.ui

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import scratchpad.desktop.AppState
import scratchpad.shared.model.Project
import scratchpad.shared.model.ProjectItems

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ItemList(state: AppState, modifier: Modifier = Modifier) {
    val selection by state.selection.collectAsState()
    val statuses by state.statuses.collectAsState()
    val groups by remember(state) { state.observeItems() }.collectAsState(emptyList<ProjectItems>())
    val statusNames = statuses.associate { it.id to it.name }
    val saved = remember(state) { state.currentEntry() }
    val listState = rememberLazyListState(saved?.scrollIndex ?: 0, saved?.scrollOffset ?: 0)
    androidx.compose.runtime.DisposableEffect(listState) {
        val source = { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
        state.listScrollSource = source
        onDispose { if (state.listScrollSource === source) state.listScrollSource = null }
    }

    if (selection.ids.isEmpty()) {
        EmptyState("Select a project to see its items", "empty-no-project", modifier)
        return
    }
    val projects by state.projects.collectAsState()
    val selected = projects.filter { it.project.id in selection.ids }
    if (groups.isEmpty()) {
        androidx.compose.foundation.layout.Column(modifier) {
            EmptyState("No items", "empty-no-items", Modifier.weight(1f))
            selected.forEach { NewItemButton(state, it.project.id, it.project.name) }
        }
        return
    }
    var editingComment by remember { mutableStateOf<Project?>(null) }
    editingComment?.let { p ->
        TrailingCommentDialog(p, state.defaultTrailingComment.value, { editingComment = null }) { state.setProjectTrailingComment(p.id, it) }
    }
    val pendingDelete by state.itemDeletion.pending.collectAsState()
    pendingDelete?.let { DeleteItemDialog(it, state.itemDeletion::confirm, state.itemDeletion::cancel) }
    LazyColumn(modifier, state = listState) {
        groups.forEach { group ->
            stickyHeader(key = "header-${group.project.id}") {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(horizontal = 12.dp).testTag("header-${group.project.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(group.project.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(
                            onClick = { editingComment = group.project },
                            modifier = Modifier.testTag("trailing-comment-${group.project.id}"),
                        ) { Text("Trailing comment…") }
                        TextButton(
                            onClick = { state.newItem(group.project.id) },
                            modifier = Modifier.testTag("new-item-${group.project.id}"),
                        ) { Text("+ New item") }
                    }
                }
            }
            items(group.items, key = { it.item.id }) { row ->
                ContextMenuArea(items = { listOf(ContextMenuItem("Delete") { state.itemDeletion.request(row.item.id) }) }) {
                ItemRowView(
                    row,
                    statusName = statusNames[row.item.statusId].orEmpty(),
                    onOpen = { state.openItem(row.item.id) },
                    onCopy = { state.copyItem(row.item.id) },
                    onComplete = { state.completeItem(row.item.id) },
                    onEmail = { state.emailItem(row.item.id) },
                    onSaveMarkdown = { state.saveItemAsMarkdown(row.item.id) },
                    onNativeShare = if (state.nativeShare != null) { a -> state.shareItemNatively(row.item.id, a) } else null,
                )
                }
            }
        }
    }
}

@Composable
private fun NewItemButton(state: AppState, projectId: Long, name: String) {
    TextButton(onClick = { state.newItem(projectId) }, modifier = Modifier.testTag("new-item-$projectId")) {
        Text("+ New item in $name")
    }
}

@Composable
private fun EmptyState(text: String, tag: String, modifier: Modifier) {
    Box(modifier.fillMaxSize().testTag(tag), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Edits the text appended to the Copy text of a project's items; empty means none. */
@Composable
private fun TrailingCommentDialog(project: Project, default: String, onDismiss: () -> Unit, onSave: (String?) -> Unit) {
    var text by remember(project.id) { mutableStateOf(project.trailingComment ?: default) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trailing comment for ${project.name}") },
        text = {
            OutlinedTextField(
                colors = fieldColors(),
                value = text,
                onValueChange = { text = it },
                minLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("trailing-comment-field"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(text); onDismiss() },
                modifier = Modifier.testTag("trailing-comment-save"),
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = { onSave(null); onDismiss() },
                    modifier = Modifier.testTag("trailing-comment-use-default"),
                ) { Text("Use default") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
