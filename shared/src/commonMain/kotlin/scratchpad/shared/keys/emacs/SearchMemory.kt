package scratchpad.shared.keys.emacs

const val SEARCH_LIST_SIZE = 16

/**
 * Recent emacs search strings, newest first, without duplicates, at most [SEARCH_LIST_SIZE].
 * Held outside the keymap and shared by every handler given the same instance; in memory only.
 */
class SearchMemory {
    private var list: List<String> = emptyList()

    val searches: List<String> get() = list

    /** The newest search string, repeated by C-s / C-r on an empty string. */
    val last: String? get() = list.firstOrNull()

    /** Remembers [q]; an empty string is ignored. */
    fun add(q: String) {
        if (q.isEmpty()) return
        list = (listOf(q) + list.filter { it != q }).take(SEARCH_LIST_SIZE)
    }
}
