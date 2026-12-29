package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.*

internal val noClip = object : ClipboardPort {
    override fun read(): String? = null
    override fun write(text: String) = error("unused")
}

internal fun ctrl(k: String) = KeyInput(k, null, ctrl = true)
internal fun meta(k: String) = KeyInput(k, null, alt = true)

/** Runs [input] on "before" where '|' marks the cursor; returns the result as text with '|'. */
internal fun run(
    before: String,
    input: KeyInput,
    field: FieldKind = FieldKind.BODY,
    state: ModeState = EmacsState(),
): Pair<String, KeyResult> {
    val c = before.indexOf('|')
    val r = EmacsKeyHandler.handle(state, input, EditorText(before.replace("|", ""), c), field, noClip)
    return r.text.text.let { it.substring(0, r.text.cursor) + "|" + it.substring(r.text.cursor) } to r
}

internal class FakeClip(var content: String? = null) : ClipboardPort {
    override fun read() = content
    override fun write(text: String) { content = text }
}

/** Drives the handler over a sequence of keys like the desktop glue does, applying clipboard effects. */
internal class Session(start: String, val clip: FakeClip = FakeClip(), val field: FieldKind = FieldKind.BODY) {
    var text = EditorText(start.replace("|", ""), start.indexOf('|').let { if (it < 0) start.length else it })
    var state: ModeState = EmacsState()
    /** Shared search history the UI would supply with every key. */
    var recent: List<String> = emptyList()

    fun key(input: KeyInput): Boolean {
        val r = EmacsKeyHandler.handle(state, input, text.copy(recentSearches = recent), field, clip)
        state = r.modeState
        text = r.text
        r.effects.forEach { if (it is KeyEffect.WriteClipboard) clip.write(it.text) }
        return r.consumed
    }

    fun type(chars: String) {
        for (c in chars) {
            if (key(KeyInput(c.toString(), c))) continue
            val old = text
            val nt = EditorText(old.text.substring(0, old.selectionStart) + c + old.text.substring(old.selectionEnd), old.selectionStart + 1)
            text = nt
            state = EmacsKeyHandler.onTextChanged(state, old, nt)
        }
    }

    /** Text with '|' at the cursor, and '[' ']' omitted; selection reported separately. */
    val shown: String get() = text.text.let { it.substring(0, text.cursor) + "|" + it.substring(text.cursor) }
    /** The marked region (mark to point); the real selection stays collapsed so the caret is drawn. */
    val selected: String get() {
        val m = state.markAnchor() ?: return ""
        return text.text.substring(minOf(m, text.cursor), maxOf(m, text.cursor))
    }
}
