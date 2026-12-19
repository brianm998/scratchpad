package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.ClipboardPort
import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.KeyEffect
import scratchpad.shared.keys.KeyHandler
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.KeyResult
import scratchpad.shared.keys.Keys
import scratchpad.shared.keys.ModeState
import scratchpad.shared.keys.TextOps

/**
 * Emacs mode state: [killText] is the clipboard entry built by consecutive kills (null when the
 * last key was not a kill); [goalColumn] is kept across consecutive C-n / C-p.
 */
data class EmacsState(val killText: String? = null, val goalColumn: Int? = null) : ModeState

/** Emacs keymap. Meta is [KeyInput.alt] (Option on macOS). */
object EmacsKeyHandler : KeyHandler {
    override fun initialState(field: FieldKind, isNewItem: Boolean): ModeState = EmacsState()

    override fun handle(
        state: ModeState,
        input: KeyInput,
        text: EditorText,
        field: FieldKind,
        clipboard: ClipboardPort,
    ): KeyResult {
        val st = state as? EmacsState ?: EmacsState()
        val s = text.text
        val pos = text.cursor

        fun move(to: Int, goal: Int? = null) =
            KeyResult(EditorText(s, to), EmacsState(null, goal), true)

        fun edit(newText: String, cursor: Int) =
            KeyResult(EditorText(newText, cursor), EmacsState(), true)

        fun kill(from: Int, to: Int, backward: Boolean): KeyResult {
            if (from >= to) return KeyResult(text, EmacsState(st.killText), true)
            val piece = s.substring(from, to)
            val acc = st.killText?.let { if (backward) piece + it else it + piece } ?: piece
            return KeyResult(
                EditorText(s.removeRange(from, to), from),
                EmacsState(acc),
                true,
                listOf(KeyEffect.WriteClipboard(acc)),
            )
        }

        fun caseWord(f: (String) -> String): KeyResult {
            val end = TextOps.emacsWordForward(s, pos)
            return edit(s.substring(0, pos) + f(s.substring(pos, end)) + s.substring(end), end)
        }

        fun capitalize(w: String): String {
            val sb = StringBuilder()
            var started = false
            for (c in w) {
                if (!started && c.isLetterOrDigit()) {
                    sb.append(c.uppercaseChar()); started = true
                } else sb.append(c.lowercaseChar())
            }
            return sb.toString()
        }

        if (input.cmd) return KeyResult(text, EmacsState(), false)

        if (input.alt && !input.ctrl) {
            val ch = input.char
            return when {
                input.key == "f" -> move(TextOps.emacsWordForward(s, pos))
                input.key == "b" -> move(TextOps.emacsWordBackward(s, pos))
                input.key == "d" -> kill(pos, TextOps.emacsWordForward(s, pos), false)
                input.key == Keys.BACKSPACE -> kill(TextOps.emacsWordBackward(s, pos), pos, true)
                input.key == "u" -> caseWord { it.uppercase() }
                input.key == "l" -> caseWord { it.lowercase() }
                input.key == "c" -> caseWord(::capitalize)
                ch == '<' || (input.key == "," && input.shift) -> move(0)
                ch == '>' || (input.key == "." && input.shift) -> move(s.length)
                else -> KeyResult(text, EmacsState(), false)
            }
        }

        if (input.ctrl && !input.alt) {
            return when (input.key) {
                "f" -> move((pos + 1).coerceAtMost(s.length))
                "b" -> move((pos - 1).coerceAtLeast(0))
                "a" -> move(TextOps.lineStart(s, pos))
                "e" -> move(TextOps.lineEnd(s, pos))
                "n", "p" -> {
                    if (field == FieldKind.TITLE) return KeyResult(text, EmacsState(), true)
                    val col = st.goalColumn ?: (pos - TextOps.lineStart(s, pos))
                    val to = if (input.key == "n") TextOps.lineDown(s, pos, col) else TextOps.lineUp(s, pos, col)
                    move(to, col)
                }
                "d" -> {
                    if (text.hasSelection) {
                        val a = minOf(text.selectionStart, text.selectionEnd)
                        val b = maxOf(text.selectionStart, text.selectionEnd)
                        edit(s.removeRange(a, b), a)
                    } else if (pos < s.length) edit(s.removeRange(pos, pos + 1), pos)
                    else KeyResult(text, EmacsState(), true)
                }
                "k" -> {
                    val end = TextOps.lineEnd(s, pos)
                    kill(pos, if (end == pos && pos < s.length) pos + 1 else end, false)
                }
                "t" -> {
                    val atEol = pos >= s.length || s[pos] == '\n'
                    val i = if (atEol) pos - 1 else pos
                    if (i < 1 || s[i - 1] == '\n' || s[i] == '\n') {
                        KeyResult(text, EmacsState(), true)
                    } else {
                        val swapped = s.substring(0, i - 1) + s[i] + s[i - 1] + s.substring(i + 1)
                        edit(swapped, if (atEol) pos else pos + 1)
                    }
                }
                else -> KeyResult(text, EmacsState(), true)
            }
        }

        return KeyResult(text, EmacsState(), false)
    }
}
