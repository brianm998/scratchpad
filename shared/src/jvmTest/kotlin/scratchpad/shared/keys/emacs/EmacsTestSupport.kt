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
