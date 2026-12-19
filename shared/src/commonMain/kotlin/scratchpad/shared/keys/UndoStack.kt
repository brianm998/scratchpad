package scratchpad.shared.keys

/** Immutable stack of [EditorText] snapshots, newest last; the oldest are dropped past [limit]. */
data class UndoStack(val items: List<EditorText> = emptyList(), val limit: Int = 200) {
    fun push(t: EditorText): UndoStack = UndoStack((items + t).takeLast(limit), limit)

    /** The newest snapshot and the stack without it, or null when empty. */
    fun pop(): Pair<EditorText, UndoStack>? =
        if (items.isEmpty()) null else items.last() to UndoStack(items.dropLast(1), limit)
}
