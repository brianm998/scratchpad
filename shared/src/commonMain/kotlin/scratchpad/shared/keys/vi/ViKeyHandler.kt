package scratchpad.shared.keys.vi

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
 * Vi keymap: Normal and Insert modes. In Normal the cursor is a one-character block,
 * represented as the selection `[pos, pos+1)` (a plain caret on an empty line).
 * Insert commands ignore counts.
 */
object ViKeyHandler : KeyHandler {
    override fun initialState(field: FieldKind, isNewItem: Boolean): ModeState =
        ViState(if (isNewItem) ViMode.INSERT else ViMode.NORMAL)

    private fun block(text: String, pos: Int): EditorText =
        if (pos < text.length && text[pos] != '\n') EditorText(text, pos, pos + 1) else EditorText(text, pos)

    /** Where the block sits, derived from the selection the field reports. */
    private fun normalPos(t: EditorText): Int =
        ViMotions.clamp(t.text, if (t.hasSelection) minOf(t.selectionStart, t.selectionEnd) else t.cursor)

    private fun isEscape(i: KeyInput) =
        (i.key == Keys.ESCAPE && !i.ctrl && !i.alt && !i.cmd) || (i.key == "[" && i.ctrl && !i.alt && !i.cmd)

    override fun handle(
        state: ModeState,
        input: KeyInput,
        text: EditorText,
        field: FieldKind,
        clipboard: ClipboardPort,
    ): KeyResult {
        val s = state as? ViState ?: ViState()
        return if (s.mode == ViMode.INSERT) insert(s, input, text) else normal(s, input, text, field)
    }

    private fun insert(s: ViState, input: KeyInput, text: EditorText): KeyResult {
        if (!isEscape(input)) return KeyResult(text, s, consumed = false)
        val t = text.text
        val c = text.cursor
        val pos = if (c > TextOps.lineStart(t, c)) c - 1 else c
        return KeyResult(block(t, pos), ViState(ViMode.NORMAL, lastFind = s.lastFind), consumed = true)
    }

    private fun normal(s: ViState, input: KeyInput, text: EditorText, field: FieldKind): KeyResult {
        if (input.cmd || input.alt) return KeyResult(text, s, consumed = false)
        val t = text.text
        val pos = normalPos(text)
        fun done(p: Int, st: ViState = s.cleared()) = KeyResult(block(t, p), st, true)
        val none = { done(pos) }

        if (isEscape(input)) return none()
        if (input.ctrl) return if (input.key == Keys.TAB) KeyResult(text, s, false) else none()

        // Some key sources report no character; fall back to the key name.
        val ch = input.char ?: input.key.singleOrNull()?.let { if (input.shift) it.uppercaseChar() else it }
        val n = s.count ?: 1

        s.pendingFind?.let { kind ->
            if (ch == null) return none()
            val st = s.cleared().copy(lastFind = ViFind(kind, ch))
            val p = ViMotions.find(t, pos, kind, ch, n) ?: pos
            return done(p, st)
        }
        if (s.pendingG) {
            return if (ch == 'g') done(gotoLine(t, s.count?.minus(1) ?: 0)) else none()
        }

        // Named keys
        when (input.key) {
            Keys.LEFT -> return motion(s, t, ViMotions.left(t, pos, n))
            Keys.RIGHT -> return motion(s, t, ViMotions.right(t, pos, n))
            Keys.UP -> return vertical(s, t, pos, -n, field)
            Keys.DOWN -> return vertical(s, t, pos, n, field)
            Keys.BACKSPACE -> return motion(s, t, ViMotions.left(t, pos, n))
            Keys.HOME -> return motion(s, t, TextOps.lineStart(t, pos))
            Keys.END -> return motion(s, t, ViMotions.lineEndMotion(t, pos, 1))
            Keys.TAB -> return KeyResult(text, s, false)
        }
        if (ch == null) return none()

        if (ch in '1'..'9' || (ch == '0' && s.count != null)) {
            val d = ch - '0'
            val c = ((s.count ?: 0) * 10 + d).coerceAtMost(99999)
            return KeyResult(block(t, pos), s.copy(count = c), true)
        }

        return when (ch) {
            'h' -> motion(s, t, ViMotions.left(t, pos, n))
            'l', ' ' -> motion(s, t, ViMotions.right(t, pos, n))
            'j' -> vertical(s, t, pos, n, field)
            'k' -> vertical(s, t, pos, -n, field)
            'w' -> motion(s, t, ViMotions.wordForward(t, pos, n, false))
            'W' -> motion(s, t, ViMotions.wordForward(t, pos, n, true))
            'b' -> motion(s, t, ViMotions.wordBack(t, pos, n, false))
            'B' -> motion(s, t, ViMotions.wordBack(t, pos, n, true))
            'e' -> motion(s, t, ViMotions.wordEnd(t, pos, n, false))
            'E' -> motion(s, t, ViMotions.wordEnd(t, pos, n, true))
            '0' -> motion(s, t, TextOps.lineStart(t, pos))
            '^' -> motion(s, t, ViMotions.firstNonBlank(t, pos))
            '$' -> motion(s, t, ViMotions.lineEndMotion(t, pos, n))
            'G' -> motion(s, t, gotoLine(t, if (s.count != null) n - 1 else Int.MAX_VALUE))
            'g' -> KeyResult(block(t, pos), s.copy(pendingG = true), true)
            'f', 'F', 't', 'T' -> KeyResult(block(t, pos), s.copy(pendingFind = ch), true)
            ';', ',' -> repeatFind(s, t, pos, n, reverse = ch == ',')
            'i' -> enterInsert(s, t, pos)
            'a' -> enterInsert(s, t, if (pos < t.length && t[pos] != '\n') pos + 1 else pos)
            'I' -> enterInsert(s, t, ViMotions.firstNonBlank(t, pos).let { if (blankLine(t, pos)) TextOps.lineEnd(t, pos) else it })
            'A' -> enterInsert(s, t, TextOps.lineEnd(t, pos))
            'o' -> openLine(s, t, pos, field, below = true)
            'O' -> openLine(s, t, pos, field, below = false)
            else -> none()
        }
    }

    private fun blankLine(t: String, pos: Int): Boolean {
        val s = TextOps.lineStart(t, pos)
        return (s until TextOps.lineEnd(t, pos)).all { t[it] == ' ' || t[it] == '\t' }
    }

    private fun gotoLine(t: String, line: Int): Int {
        val last = ViMotions.lineCount(t) - 1
        val off = ViMotions.lineOffset(t, minOf(line, last))
        return ViMotions.firstNonBlank(t, off)
    }

    private fun motion(s: ViState, t: String, p: Int) = KeyResult(block(t, p), s.cleared(), true)

    private fun enterInsert(s: ViState, t: String, p: Int) =
        KeyResult(EditorText(t, p), ViState(ViMode.INSERT, lastFind = s.lastFind), true)

    private fun openLine(s: ViState, t: String, pos: Int, field: FieldKind, below: Boolean): KeyResult {
        if (field == FieldKind.TITLE) {
            val p = if (below) TextOps.lineEnd(t, pos) else TextOps.lineStart(t, pos)
            return enterInsert(s, t, p)
        }
        val at = if (below) TextOps.lineEnd(t, pos) else TextOps.lineStart(t, pos)
        val nt = t.substring(0, at) + "\n" + t.substring(at)
        return KeyResult(EditorText(nt, at + if (below) 1 else 0), ViState(ViMode.INSERT, lastFind = s.lastFind), true)
    }

    private fun repeatFind(s: ViState, t: String, pos: Int, n: Int, reverse: Boolean): KeyResult {
        val f = s.lastFind ?: return motion(s, t, pos)
        val kind = if (reverse) ViMotions.reverse(f.kind) else f.kind
        val p = ViMotions.find(t, pos, kind, f.target, n, repeated = true) ?: pos
        return motion(s, t, p)
    }

    private fun vertical(s: ViState, t: String, pos: Int, n: Int, field: FieldKind): KeyResult {
        if (field == FieldKind.TITLE) {
            val fx = if (n > 0) listOf(KeyEffect.FocusBody) else emptyList()
            return KeyResult(block(t, pos), s.cleared(), true, fx)
        }
        if (n < 0 && TextOps.lineStart(t, pos) == 0) {
            return KeyResult(block(t, pos), s.cleared(), true, listOf(KeyEffect.FocusTitle))
        }
        val col = s.column ?: (pos - TextOps.lineStart(t, pos))
        val p = ViMotions.vertical(t, pos, n, col)
        return KeyResult(block(t, p), s.cleared(keepColumn = false).copy(column = col), true)
    }
}
