package scratchpad.desktop.platform

import androidx.compose.ui.input.key.KeyEventType

/**
 * Drops the typed-character event that follows a key press the editing mode consumed.
 * macOS delivers it separately (type Unknown), so Option-F would move by a word and then
 * insert "ƒ". Shared by all mode fields: a consumed key can move focus, and its typed
 * event then arrives at the other field.
 */
class TypedEventGuard {
    private var consumed = false

    /** Call on every key press; [consumedByHandler] is false for presses the handler never saw. */
    fun keyDown(consumedByHandler: Boolean) {
        consumed = consumedByHandler
    }

    /** True when [type] is the typed event of a consumed press; it is swallowed once. */
    fun swallows(type: KeyEventType): Boolean {
        if (type != KeyEventType.Unknown || !consumed) return false
        consumed = false
        return true
    }
}
