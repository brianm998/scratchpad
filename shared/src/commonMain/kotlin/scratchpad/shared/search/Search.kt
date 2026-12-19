package scratchpad.shared.search

import scratchpad.shared.model.Item
import scratchpad.shared.model.ItemFilter
import scratchpad.shared.model.Project

enum class SearchScope(internal val column: String?) {
    EVERYTHING(null), TITLE("title"), BODY("body"), ATTACHMENTS("attachment_names"),
}

data class SearchQuery(
    val text: String,
    val scope: SearchScope = SearchScope.EVERYTHING,
    val hasAttachments: Boolean = false,
    val filter: ItemFilter,
)

data class SearchResult(
    val item: Item,
    /** Ranges (end exclusive) of [Item.title] to highlight. */
    val titleHighlights: List<IntRange>,
    /** One-line body snippet around the match. */
    val snippet: String,
    /** Names of attachments matching the query words. */
    val matchingAttachmentNames: List<String>,
    val attachmentCount: Long,
)

data class SearchResultGroup(val project: Project, val results: List<SearchResult>)

/** Builds a safe FTS5 MATCH expression from user text, or null when there is nothing to search. */
internal fun buildMatchExpression(text: String, scope: SearchScope): String? {
    val words = searchWords(text)
    if (words.isEmpty()) return null
    val terms = words.joinToString(" AND ") { "\"${it.replace("\"", "\"\"")}\"*" }
    val column = scope.column ?: return terms
    return "{$column} : ($terms)"
}

internal fun searchWords(text: String): List<String> =
    text.split(Regex("\\s+")).filter { w -> w.any { it.isLetterOrDigit() } }

/** Converts text containing \u0001 / \u0002 markers into plain text plus highlight ranges. */
internal fun parseHighlights(marked: String): Pair<String, List<IntRange>> {
    val sb = StringBuilder()
    val ranges = mutableListOf<IntRange>()
    var start = -1
    for (c in marked) {
        when (c) {
            '\u0001' -> start = sb.length
            '\u0002' -> {
                if (start >= 0 && sb.length > start) ranges += start until sb.length
                start = -1
            }
            else -> sb.append(c)
        }
    }
    return sb.toString() to ranges
}
