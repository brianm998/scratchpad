package scratchpad.shared.search

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import scratchpad.shared.db.ScratchPadDatabase
import scratchpad.shared.model.Item
import scratchpad.shared.model.Priority
import scratchpad.shared.model.Project

class SearchRepository(private val db: ScratchPadDatabase) {
    /**
     * Items matching [query], grouped by project (ordered by name) and, within a group, by
     * bm25 relevance then priority. Empty or symbol-only text yields no results.
     */
    fun search(query: SearchQuery): Flow<List<SearchResultGroup>> {
        val match = buildMatchExpression(query.text, query.scope) ?: return flowOf(emptyList())
        val words = searchWords(query.text).map { it.lowercase() }
        return db.searchQueries.searchItems(match).asFlow().mapToList(Dispatchers.Default).map { rows ->
            val results = rows.mapIndexedNotNull { index, r ->
                val item = Item(
                    r.id, r.project_id, r.status_id, Priority.valueOf(r.priority),
                    r.title, r.body, r.created_at, r.updated_at,
                )
                if (!query.filter.matches(item)) return@mapIndexedNotNull null
                if (query.hasAttachments && r.attachment_count == 0L) return@mapIndexedNotNull null
                val names = if (query.scope == SearchScope.TITLE || query.scope == SearchScope.BODY) {
                    emptyList()
                } else {
                    db.attachmentQueries.selectAttachmentsForItem(r.id).executeAsList()
                        .map { it.original_name }
                        .filter { n -> val l = n.lowercase(); words.any { l.contains(it) } }
                }
                val (_, ranges) = parseHighlights(r.title_marked ?: r.title)
                Ranked(
                    index, r.project_id to r.project_name,
                    SearchResult(item, ranges, (r.body_snippet ?: "").replace(Regex("\\s+"), " ").trim(), names, r.attachment_count),
                )
            }
            results.groupBy { it.project }
                .map { (key, group) ->
                    val created = db.projectQueries.selectProjectById(key.first).executeAsOne().created_at
                    SearchResultGroup(
                        Project(key.first, key.second, created),
                        group.sortedWith(
                            compareBy<Ranked> { it.rank }.thenBy { it.result.item.priority.rank },
                        ).map { it.result },
                    )
                }
                .sortedWith(
                    compareBy<SearchResultGroup, String>(String.CASE_INSENSITIVE_ORDER) { it.project.name }
                        .thenBy { it.project.id },
                )
        }
    }

    private class Ranked(val rank: Int, val project: Pair<Long, String>, val result: SearchResult)
}
