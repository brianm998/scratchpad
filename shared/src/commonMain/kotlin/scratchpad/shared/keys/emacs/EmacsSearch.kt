package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.SearchView
import scratchpad.shared.keys.TextOps

/**
 * Immutable state of an emacs incremental search (C-s / C-r), with the pure functions that advance it.
 * Match ranges are [start, end) offsets. [history] holds the earlier steps (each without its own
 * history) so Backspace can restore one exactly.
 */
data class EmacsSearch(
    val string: String = "",
    val forward: Boolean = true,
    /** Cursor when the search began. */
    val origin: Int = 0,
    /** Cursor now: end of the match when forward, its start when backward. */
    val cursor: Int = 0,
    val matchStart: Int? = null,
    val matchEnd: Int? = null,
    /** Length of the part of [string] that matched; the rest is the failing part. */
    val matchedLen: Int = 0,
    val failing: Boolean = false,
    val wrapped: Boolean = false,
    val history: List<EmacsSearch> = emptyList(),
    /** M-c override of the case rule: true ignores case, false is exact; null follows the upper-case rule. */
    val caseFold: Boolean? = null,
    /** Index in the search list of the string recalled by M-p / M-n; -1 when typed. */
    val recalled: Int = -1,
) {
    /** Whether this search ignores case now. */
    val folding: Boolean get() = caseFold ?: folds(string)

    private fun pushed() = history + copy(history = emptyList())

    private fun found(q: String, at: Int, fwd: Boolean, didWrap: Boolean) = copy(
        string = q, forward = fwd, cursor = if (fwd) at + q.length else at,
        matchStart = at, matchEnd = at + q.length, matchedLen = q.length,
        failing = false, wrapped = wrapped || didWrap, history = pushed(),
    )

    private fun missed(q: String, fwd: Boolean) = copy(
        string = q, forward = fwd, failing = true,
        matchedLen = if (failing) matchedLen else string.length, history = pushed(),
    )

    /** Adds [c] to the string and retries from the start of the current match. */
    fun type(c: Char, text: String): EmacsSearch = add(c.toString(), text, fold = null)

    /** Adds [piece] (lower-cased when the search ignores case) and retries from the start of the current match. */
    fun add(piece: String, text: String, fold: Boolean? = folding): EmacsSearch {
        if (piece.isEmpty()) return this
        val q = string + if (fold == true) piece.lowercase() else piece
        val at = if (forward) findForward(text, q, matchStart ?: cursor, caseFold)
        else findBackward(text, q, matchStart?.plus(q.length) ?: cursor, caseFold)
        return (if (at != null) found(q, at, forward, false) else missed(q, forward)).copy(recalled = -1)
    }

    /** C-w: the text from the end of the match through the end of the next word, or one character. */
    fun addWord(text: String): EmacsSearch {
        val from = matchEnd ?: cursor
        if (from >= text.length) return this
        val end = TextOps.emacsWordForward(text, from)
        val isWord = end > from && TextOps.emacsWordBackward(text, end) <= from
        return add(text.substring(from, if (isWord) end else from + 1), text)
    }

    /** M-c: switches case sensitivity and searches again from the start of the current match. */
    fun toggleCase(text: String): EmacsSearch {
        val flipped = copy(caseFold = !folding, history = pushed())
        if (string.isEmpty()) return flipped
        val at = if (forward) findForward(text, string, matchStart ?: cursor, flipped.caseFold)
        else findBackward(text, string, matchStart?.plus(string.length) ?: cursor, flipped.caseFold)
        return if (at != null) flipped.copy(
            cursor = if (forward) at + string.length else at, matchStart = at, matchEnd = at + string.length,
            matchedLen = string.length, failing = false,
        ) else flipped.copy(failing = true, matchedLen = if (failing) matchedLen else string.length)
    }

    /** M-p ([older] true) / M-n: replaces the string by a neighbour in [searches]; null at either end. */
    fun recall(older: Boolean, searches: List<String>, text: String): EmacsSearch? {
        val i = if (older) recalled + 1 else recalled - 1
        if (i < 0 || i >= searches.size) return null
        val q = searches[i]
        val at = if (forward) findForward(text, q, origin, caseFold) else findBackward(text, q, origin, caseFold)
        val base = copy(
            string = q, recalled = i, wrapped = false, history = pushed(),
            matchStart = null, matchEnd = null, cursor = origin,
        )
        return if (at != null) base.copy(
            cursor = if (forward) at + q.length else at, matchStart = at, matchEnd = at + q.length,
            matchedLen = q.length, failing = false,
        ) else base.copy(failing = true, matchedLen = 0)
    }

    /** C-s ([fwd] true) or C-r: the next match, wrapping when the search is already failing in that direction. */
    fun repeat(fwd: Boolean, text: String, last: String?): EmacsSearch {
        val q = string.ifEmpty { last.orEmpty() }
        if (q.isEmpty()) return copy(forward = fwd)
        val wrap = failing && fwd == forward
        val at = when {
            wrap -> if (fwd) findForward(text, q, 0, caseFold) else findBackward(text, q, text.length, caseFold)
            fwd -> findForward(text, q, cursor, caseFold)
            else -> findBackward(text, q, cursor, caseFold)
        }
        val r = if (at != null) found(q, at, fwd, wrap) else missed(q, fwd)
        return if (string.isEmpty()) r.copy(recalled = 0) else r
    }

    /** Backspace: the step before the last one, or null at the very start. */
    fun back(): EmacsSearch? = history.lastOrNull()?.copy(history = history.dropLast(1))

    /** First C-g while failing: the last step that was not failing, or null when not failing. */
    fun dropFailing(): EmacsSearch? {
        if (!failing) return null
        val i = history.indexOfLast { !it.failing }
        return if (i < 0) null else history[i].copy(history = history.take(i))
    }

    fun view(text: String): SearchView = SearchView(
        forward = forward,
        matched = string.take(matchedLen),
        failingPart = string.drop(matchedLen),
        failing = failing,
        wrapped = wrapped,
        current = if (matchStart != null && matchEnd != null && !failing) matchStart until matchEnd else null,
        all = allMatches(text, string, caseFold),
    )

    companion object {
        /** Case is ignored unless the query has an upper-case letter. */
        private fun folds(q: String) = q.none { it.isUpperCase() }

        private fun matchesAt(text: String, q: String, i: Int, fold: Boolean): Boolean {
            for (k in q.indices) if (!text[i + k].equals(q[k], ignoreCase = fold)) return false
            return true
        }

        fun findForward(text: String, q: String, from: Int, caseFold: Boolean? = null): Int? {
            if (q.isEmpty()) return null
            val fold = caseFold ?: folds(q)
            for (i in from.coerceAtLeast(0)..text.length - q.length) if (matchesAt(text, q, i, fold)) return i
            return null
        }

        /** The last match that ends at or before [maxEnd]. */
        fun findBackward(text: String, q: String, maxEnd: Int, caseFold: Boolean? = null): Int? {
            if (q.isEmpty()) return null
            val fold = caseFold ?: folds(q)
            for (i in minOf(maxEnd, text.length) - q.length downTo 0) if (matchesAt(text, q, i, fold)) return i
            return null
        }

        /** All non-overlapping matches of [q] in [text], in order. */
        fun allMatches(text: String, q: String, caseFold: Boolean? = null): List<IntRange> {
            val out = mutableListOf<IntRange>()
            var from = 0
            while (true) {
                val at = findForward(text, q, from, caseFold) ?: break
                out += at until at + q.length
                from = at + q.length
            }
            return out
        }
    }
}
