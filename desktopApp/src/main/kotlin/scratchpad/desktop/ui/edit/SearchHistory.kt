package scratchpad.desktop.ui.edit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Finished incremental searches shared by all title and body fields, newest first, without
 * duplicates (a repeated search moves to the front), at most [LIMIT]. Kept in memory only.
 */
class SearchHistory {
    var entries: List<String> by mutableStateOf(emptyList())
        private set

    fun remember(query: String) {
        if (query.isEmpty()) return
        entries = (listOf(query) + entries.filter { it != query }).take(LIMIT)
    }

    companion object {
        const val LIMIT = 16
    }
}
