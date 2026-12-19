package scratchpad.desktop.ui.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import scratchpad.desktop.AppState
import scratchpad.desktop.ui.CompleteButton
import scratchpad.desktop.ui.CopyButton
import scratchpad.shared.search.SearchResultGroup

/** Search results grouped by project; replaces the item list while a search is active. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchResults(state: AppState, modifier: Modifier = Modifier) {
    val groups by remember(state) { state.observeSearch() }.collectAsState(emptyList<SearchResultGroup>())
    val active by state.activeSearch.collectAsState()
    val saved = remember(state) { state.currentEntry() }
    val listState = rememberLazyListState(saved?.scrollIndex ?: 0, saved?.scrollOffset ?: 0)
    DisposableEffect(listState) {
        val source = { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
        state.listScrollSource = source
        onDispose { if (state.listScrollSource === source) state.listScrollSource = null }
    }
    if (groups.isEmpty()) {
        Box(modifier.fillMaxSize().testTag("search-empty"), contentAlignment = Alignment.Center) {
            Text("No results", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(modifier.testTag("search-results"), state = listState) {
        groups.forEach { group ->
            stickyHeader(key = "search-header-${group.project.id}") {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        group.project.name,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).testTag("search-header-${group.project.id}"),
                    )
                }
            }
            items(group.results, key = { it.item.id }) { r ->
                val id = r.item.id
                Row(
                    Modifier.fillMaxWidth().clickable { state.openItem(id) }.padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("search-result-$id"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        if (r.item.title.isEmpty()) {
                            Text("Untitled", modifier = Modifier.testTag("search-title-$id"))
                        } else {
                            Text(
                                highlighted(r.item.title, r.titleHighlights),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("search-title-$id"),
                            )
                        }
                        if (r.snippet.isNotEmpty()) {
                            Text(
                                highlighted(r.snippet, wordRanges(r.snippet, active.text)),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.testTag("search-snippet-$id"),
                            )
                        }
                        r.matchingAttachmentNames.forEach { name ->
                            Text(
                                highlighted(name, wordRanges(name, active.text)),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.testTag("search-attachment-$id"),
                            )
                        }
                    }
                    CopyButton({ state.copyItem(id) }, tag = "search-copy-$id")
                    CompleteButton({ state.completeItem(id) }, tag = "search-complete-$id")
                }
            }
        }
    }
}
