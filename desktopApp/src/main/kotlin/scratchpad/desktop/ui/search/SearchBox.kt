package scratchpad.desktop.ui.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import scratchpad.desktop.AppState
import scratchpad.shared.search.SearchScope

private val scopeLabels = listOf(
    SearchScope.EVERYTHING to "Everything",
    SearchScope.TITLE to "Title",
    SearchScope.BODY to "Body",
    SearchScope.ATTACHMENTS to "Attachments",
)

/** Fixed search box at the top of the left pane, with scope chips and the Has attachments toggle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchBox(state: AppState, modifier: Modifier = Modifier) {
    val input by state.searchInput.collectAsState()
    val active by state.activeSearch.collectAsState()
    val focusToken by state.searchFocusRequest.collectAsState()
    val focus = remember { FocusRequester() }
    var text by remember { mutableStateOf(input) }
    LaunchedEffect(input) { if (text != input) text = input }
    LaunchedEffect(focusToken) { if (focusToken > 0) focus.requestFocus() }
    Column(modifier.padding(horizontal = 8.dp, vertical = 4.dp).testTag("search-slot")) {
        OutlinedTextField(
            colors = fieldColors(),
            value = text,
            onValueChange = { text = it; state.setSearchText(it) },
            singleLine = true,
            placeholder = { Text("Search") },
            trailingIcon = {
                if (text.isNotEmpty()) {
                    IconButton(onClick = { text = ""; state.clearSearch() }, modifier = Modifier.testTag("search-clear")) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("search-field")
                .onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                        text = ""
                        state.clearSearch()
                        true
                    } else {
                        false
                    }
                },
        )
        val scope = SearchScope.entries.firstOrNull { it.name == active.scope } ?: SearchScope.EVERYTHING
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
            Column {
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                    scopeLabels.take(2).forEach { (s, label) -> ScopeChip(state, s, label, s == scope) }
                }
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                    scopeLabels.drop(2).forEach { (s, label) -> ScopeChip(state, s, label, s == scope) }
                }
                FilterChip(
                    selected = active.hasAttachments,
                    onClick = state::toggleHasAttachments,
                    label = { Text("Has attachments") },
                    modifier = Modifier.testTag("search-has-attachments"),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScopeChip(state: AppState, scope: SearchScope, label: String, selected: Boolean) {
    FilterChip(
        selected = selected,
        onClick = { state.setSearchScope(scope) },
        label = { Text(label) },
        modifier = Modifier.testTag("search-scope-${scope.name}"),
    )
}
