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
import scratchpad.shared.keys.UndoStack

/**
 * Emacs mode state: [killText] is the clipboard entry built by consecutive kills (null when the
 * last key was not a kill); [goalColumn] is kept across consecutive C-n / C-p.
 */
data class EmacsState(
    val killText: String? = null,
    val goalColumn: Int? = null,
    val mark: Int? = null,
    val undo: UndoStack = UndoStack(),
    val typing: Boolean = false,
) : ModeState

/** Emacs keymap. Meta is [KeyInput.alt] (Option on macOS). */
object EmacsKeyHandler : KeyHandler {
    override fun initialState(field: FieldKind, isNewItem: Boolean): ModeState = EmacsState()

    override fun onTextChanged(state: ModeState, old: EditorText, new: EditorText): ModeState {
        val st = state as? EmacsState ?: EmacsState()
        if (old.text == new.text) return st.copy(typing = false)
        val insert = new.text.length > old.text.length && !new.hasSelection
        return if (insert && st.typing) st.copy(mark = null)
        else st.copy(undo = st.undo.push(old), mark = null, typing = insert, killText = null, goalColumn = null)
    }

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

        val mark = st.mark
        val keep = EmacsState(mark = mark, undo = st.undo)

        fun move(to: Int, goal: Int? = null) =
            KeyResult(EditorText(s, mark ?: to, to), keep.copy(goalColumn = goal), true)

        fun edit(newText: String, cursor: Int) =
            KeyResult(EditorText(newText, cursor), EmacsState(undo = st.undo.push(text)), true)

        fun region(): Pair<Int, Int>? = when {
            mark != null -> minOf(mark, pos) to maxOf(mark, pos)
            text.hasSelection -> minOf(text.selectionStart, text.selectionEnd) to maxOf(text.selectionStart, text.selectionEnd)
            else -> null
        }

        fun kill(from: Int, to: Int, backward: Boolean): KeyResult {
            if (from >= to) return KeyResult(text, keep.copy(killText = st.killText), true)
            val piece = s.substring(from, to)
            val acc = st.killText?.let { if (backward) piece + it else it + piece } ?: piece
            return KeyResult(
                EditorText(s.removeRange(from, to), from),
                EmacsState(acc, undo = st.undo.push(text)),
                true,
                listOf(KeyEffect.WriteClipboard(acc)),
            )
        }

        fun copyRegion(): KeyResult {
            val r = region() ?: return KeyResult(text, keep.copy(mark = null), true)
            return KeyResult(
                EditorText(s, pos), EmacsState(undo = st.undo), true,
                listOf(KeyEffect.WriteClipboard(s.substring(r.first, r.second))),
            )
        }

        fun killRegion(): KeyResult {
            val r = region() ?: return KeyResult(text, keep.copy(mark = null), true)
            return KeyResult(
                EditorText(s.removeRange(r.first, r.second), r.first),
                EmacsState(undo = st.undo.push(text)), true,
                listOf(KeyEffect.WriteClipboard(s.substring(r.first, r.second))),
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

        val plainChar = input.char != null && !input.ctrl && !input.alt
        val passthrough = KeyResult(text, keep.copy(typing = plainChar && st.typing), false)
        if (input.cmd) return KeyResult(text, keep, false)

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
                input.key == "w" -> copyRegion()
                else -> KeyResult(text, keep, false)
            }
        }

        if (input.ctrl && !input.alt) {
            val isUndo = input.key == "/" || input.key == "_" || (input.key == "-" && input.shift)
            if (isUndo) {
                val (prev, rest) = st.undo.pop() ?: return KeyResult(text, keep, true)
                return KeyResult(prev, EmacsState(undo = rest), true)
            }
            return when (input.key) {
                Keys.SPACE, "@", "2" -> if (input.key == "2" && !input.shift) KeyResult(text, keep, true)
                    else KeyResult(EditorText(s, pos), keep.copy(mark = pos), true)
                "g" -> KeyResult(EditorText(s, pos), EmacsState(undo = st.undo), true)
                "w" -> killRegion()
                "y" -> {
                    val clip = clipboard.read()
                    if (clip.isNullOrEmpty()) KeyResult(text, keep, true)
                    else {
                        val r = region()
                        val a = r?.first ?: pos
                        val b = r?.second ?: pos
                        edit(s.substring(0, a) + clip + s.substring(b), a + clip.length)
                    }
                }
                "f" -> move((pos + 1).coerceAtMost(s.length))
                "b" -> move((pos - 1).coerceAtLeast(0))
                "a" -> move(TextOps.lineStart(s, pos))
                "e" -> move(TextOps.lineEnd(s, pos))
                "n", "p" -> {
                    if (field == FieldKind.TITLE) return KeyResult(text, keep, true)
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
                    else KeyResult(text, keep, true)
                }
                "k" -> {
                    val end = TextOps.lineEnd(s, pos)
                    kill(pos, if (end == pos && pos < s.length) pos + 1 else end, false)
                }
                "t" -> {
                    val atEol = pos >= s.length || s[pos] == '\n'
                    val i = if (atEol) pos - 1 else pos
                    if (i < 1 || s[i - 1] == '\n' || s[i] == '\n') {
                        KeyResult(text, keep, true)
                    } else {
                        val swapped = s.substring(0, i - 1) + s[i] + s[i - 1] + s.substring(i + 1)
                        edit(swapped, if (atEol) pos else pos + 1)
                    }
                }
                else -> KeyResult(text, keep, true)
            }
        }

        return passthrough
    }
}
