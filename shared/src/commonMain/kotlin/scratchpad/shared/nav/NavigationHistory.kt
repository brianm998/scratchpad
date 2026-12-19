package scratchpad.shared.nav

/** Browser-style navigation history. Pure; persistence lives in [NavStateRepository]. */
class NavigationHistory(
    entries: List<NavEntry> = emptyList(),
    position: Int = if (entries.isEmpty()) -1 else entries.size - 1,
    private val capacity: Int = MAX_ENTRIES,
) {
    private val stack = ArrayList(entries)
    var position: Int = position.coerceIn(if (stack.isEmpty()) -1 else 0, stack.size - 1)
        private set

    val entries: List<NavEntry> get() = stack.toList()
    val current: NavEntry? get() = stack.getOrNull(position)
    val canGoBack: Boolean get() = position > 0
    val canGoForward: Boolean get() = position < stack.size - 1

    fun navigate(entry: NavEntry) {
        if (entry == current) return
        while (stack.size > position + 1) stack.removeAt(stack.size - 1)
        stack.add(entry)
        while (stack.size > capacity) stack.removeAt(0)
        position = stack.size - 1
    }

    /** Saves state (scroll, cursor) into the current entry. */
    fun updateCurrent(transform: (NavEntry) -> NavEntry) {
        val c = current ?: return
        stack[position] = transform(c)
    }

    /** Moves to the nearest earlier valid entry; returns it, or null (position unchanged). */
    fun back(isValid: (NavEntry) -> Boolean = { true }): NavEntry? {
        var i = position - 1
        while (i >= 0 && !isValid(stack[i])) i--
        if (i < 0) return null
        position = i
        return stack[i]
    }

    fun forward(isValid: (NavEntry) -> Boolean = { true }): NavEntry? {
        var i = position + 1
        while (i < stack.size && !isValid(stack[i])) i++
        if (i >= stack.size) return null
        position = i
        return stack[i]
    }

    companion object {
        const val MAX_ENTRIES = 200
    }
}
