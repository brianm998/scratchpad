package scratchpad.shared.model

/**
 * Immutable multi-selection of projects. [anchor] is the last single-clicked or toggled project,
 * the fixed end of a Shift-click range.
 */
data class ProjectSelection(val ids: Set<Long> = emptySet(), val anchor: Long? = null) {
    /** Plain click: select only [id]. */
    fun single(id: Long) = ProjectSelection(setOf(id), id)

    /** Cmd/Ctrl-click: add or remove [id]. */
    fun toggle(id: Long) = ProjectSelection(if (id in ids) ids - id else ids + id, id)

    /** Shift-click: select everything between the anchor and [id] in [ordered]; the anchor stays. */
    fun range(id: Long, ordered: List<Long>): ProjectSelection {
        val from = anchor?.let { ordered.indexOf(it) } ?: -1
        val to = ordered.indexOf(id)
        if (from < 0 || to < 0) return single(id)
        val slice = ordered.subList(minOf(from, to), maxOf(from, to) + 1)
        return ProjectSelection(slice.toSet(), anchor)
    }

    fun click(id: Long, ordered: List<Long>, toggle: Boolean, range: Boolean): ProjectSelection = when {
        range -> range(id, ordered)
        toggle -> toggle(id)
        else -> single(id)
    }
}
