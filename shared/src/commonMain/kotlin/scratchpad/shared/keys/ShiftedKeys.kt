package scratchpad.shared.keys

/**
 * Shift+Enter and Shift+Backspace, where Shift is to be ignored but the text field has no binding.
 * Returns the edited text, or null when [input] is not one of these (or changes nothing). Only for
 * key presses the [KeyHandler] did not consume. [previousBreak] gives the offset a plain Backspace
 * at the given cursor deletes back to; a surrogate pair is never split, whatever it answers.
 */
fun shiftedKeyEdit(
    input: KeyInput,
    text: EditorText,
    field: FieldKind,
    previousBreak: (String, Int) -> Int = { _, i -> i - 1 },
): EditorText? {
    if (!input.shift || input.ctrl || input.alt || input.cmd) return null
    val s = text.text
    val a = minOf(text.selectionStart, text.selectionEnd)
    val b = maxOf(text.selectionStart, text.selectionEnd)
    return when (input.key) {
        Keys.ENTER ->
            if (field == FieldKind.TITLE) null
            else EditorText(s.substring(0, a) + "\n" + s.substring(b), a + 1)
        Keys.BACKSPACE -> when {
            a != b -> EditorText(s.removeRange(a, b), a)
            a == 0 -> null
            else -> {
                var from = previousBreak(s, a).coerceIn(0, a - 1)
                if (from > 0 && s[from].isLowSurrogate() && s[from - 1].isHighSurrogate()) from--
                EditorText(s.removeRange(from, a), from)
            }
        }
        else -> null
    }
}
