package scratchpad.shared.keys.emacs

/** One state of an incremental search; the newest is the current one. */
data class IsearchStep(
    val query: String,
    val forward: Boolean,
    /** Start and end of the current match; null before the first match. */
    val matchStart: Int?,
    val matchEnd: Int?,
    val point: Int,
    val failing: Boolean,
    val wrapped: Boolean,
    /** Length of the longest query prefix that matched. */
    val matchedLength: Int,
)

/** What [Isearch.cancel] does: keep searching with a new value, or end the search at [origin]. */
sealed class IsearchCancel {
    data class Continue(val search: Isearch) : IsearchCancel()
    data class End(val origin: Int) : IsearchCancel()
}

/**
 * Pure incremental-search state, following emacs. Immutable: every operation
 * returns a new value. The text is passed to each operation, never stored.
 */
data class Isearch(val origin: Int, val steps: List<IsearchStep>) {
    init {
        require(steps.isNotEmpty())
    }

    val current: IsearchStep get() = steps.last()
    val query: String get() = current.query
    val forward: Boolean get() = current.forward
    val point: Int get() = current.point
    val failing: Boolean get() = current.failing
    val wrapped: Boolean get() = current.wrapped

    /** Wrapped, and point has passed the origin again. */
    val overwrapped: Boolean
        get() = wrapped && if (forward) point > origin else point < origin

    val prompt: String
        get() {
            val words = buildList {
                if (failing) add("Failing")
                if (wrapped) add(if (overwrapped) "Overwrapped" else "Wrapped")
            }
            val sb = StringBuilder()
            words.forEachIndexed { i, w -> sb.append(if (i == 0) w else w.lowercase()).append(' ') }
            sb.append("I-search")
            if (!forward) sb.append(" backward")
            return sb.append(": ").toString()
        }

    fun append(text: String, chars: String): Isearch {
        val cur = current
        val q = cur.query + chars
        if (chars.isEmpty()) return this
        if (cur.failing) return push(cur.copy(query = q))
        val ic = ignoreCase(q)
        val found = if (cur.forward) {
            indexFrom(text, q, cur.matchStart ?: origin, ic)
        } else {
            val max = if (cur.matchStart != null) cur.matchStart else origin - q.length
            lastIndexUpTo(text, q, max, ic)
        }
        return push(stepFor(cur, q, found, cur.forward, cur.wrapped))
    }

    fun repeat(text: String, forward: Boolean): Isearch {
        val cur = current
        if (cur.query.isEmpty()) return push(cur.copy(forward = forward))
        val q = cur.query
        val ic = ignoreCase(q)
        if (forward != cur.forward) {
            val found = if (forward) indexFrom(text, q, cur.point, ic)
            else lastIndexUpTo(text, q, cur.point - q.length, ic)
            return push(stepFor(cur, q, found, forward, cur.wrapped))
        }
        if (cur.failing) {
            val found = if (forward) indexFrom(text, q, 0, ic)
            else lastIndexUpTo(text, q, text.length - q.length, ic)
            return push(stepFor(cur, q, found, forward, true))
        }
        val found = if (forward) indexFrom(text, q, cur.matchEnd ?: cur.point, ic)
        else lastIndexUpTo(text, q, (cur.matchStart ?: cur.point) - q.length, ic)
        return push(stepFor(cur, q, found, forward, cur.wrapped))
    }

    /** Drops the newest step; the first step is kept. */
    fun back(): Isearch = if (steps.size == 1) this else Isearch(origin, steps.dropLast(1))

    fun cancel(): IsearchCancel {
        if (!failing) return IsearchCancel.End(origin)
        val keep = steps.indexOfLast { !it.failing }
        return if (keep < 0) IsearchCancel.End(origin) else IsearchCancel.Continue(Isearch(origin, steps.take(keep + 1)))
    }

    private fun push(step: IsearchStep) = Isearch(origin, steps + step)

    private fun stepFor(cur: IsearchStep, q: String, found: Int?, forward: Boolean, wrapped: Boolean): IsearchStep =
        if (found == null) {
            cur.copy(
                query = q, forward = forward, failing = true, wrapped = wrapped,
                matchedLength = if (cur.failing) cur.matchedLength else cur.query.length,
            )
        } else {
            IsearchStep(q, forward, found, found + q.length, if (forward) found + q.length else found, false, wrapped, q.length)
        }

    companion object {
        fun start(pos: Int, forward: Boolean): Isearch =
            Isearch(pos, listOf(IsearchStep("", forward, null, null, pos, false, false, 0)))

        /**
         * All non-overlapping matches of [query] in [text] except [current] and anything
         * overlapping it, in order, with the search's case rule. An empty query has none.
         */
        fun otherMatches(text: String, query: String, current: IntRange?): List<IntRange> {
            if (query.isEmpty()) return emptyList()
            val ic = ignoreCase(query)
            val out = mutableListOf<IntRange>()
            val curStart = current?.first ?: text.length
            val curEnd = if (current != null) current.last + 1 else text.length
            var from = 0
            while (true) {
                val at = indexFrom(text, query, from, ic) ?: break
                if (at + query.length > curStart) break
                out += at until at + query.length
                from = at + query.length
            }
            if (current != null) {
                from = curEnd
                while (true) {
                    val at = indexFrom(text, query, from, ic) ?: break
                    out += at until at + query.length
                    from = at + query.length
                }
            }
            return out
        }

        /** Case is ignored unless the query has an upper-case letter. */
        private fun ignoreCase(q: String) = q.none { it.isUpperCase() }

        private fun indexFrom(text: String, q: String, from: Int, ic: Boolean): Int? {
            if (from > text.length) return null
            return text.indexOf(q, maxOf(from, 0), ic).takeIf { it >= 0 }
        }

        private fun lastIndexUpTo(text: String, q: String, maxStart: Int, ic: Boolean): Int? {
            if (maxStart < 0) return null
            return text.lastIndexOf(q, minOf(maxStart, text.length), ic).takeIf { it >= 0 }
        }
    }
}
