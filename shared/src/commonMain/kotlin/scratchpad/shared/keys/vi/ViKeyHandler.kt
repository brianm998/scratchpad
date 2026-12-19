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
import scratchpad.shared.keys.UndoStack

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
        return when (s.mode) {
            ViMode.INSERT -> handleInsert(s, input, text)
            ViMode.VISUAL, ViMode.VISUAL_LINE -> handleVisual(s, input, text, field, clipboard)
            ViMode.NORMAL -> handleNormal(s, input, text, field, clipboard)
        }
    }

    private fun keyChar(i: KeyInput): Char? = i.char ?: i.key.singleOrNull()?.let { if (i.shift) it.uppercaseChar() else it }

    private fun handleInsert(s: ViState, input: KeyInput, text: EditorText): KeyResult {
        val r = insert(s, input, text)
        if (!isEscape(input)) return r
        return finishInsert(s, r, text, s.insertStart, s.recording, replayText = null)
    }

    /** Ends an Insert session: records the undo step and the `.` command. */
    private fun finishInsert(s: ViState, r: KeyResult, text: EditorText, start: EditorText?, rec: List<KeyInput>, replayText: String?): KeyResult {
        val inserted = replayText ?: if (start != null) {
            val delta = text.text.length - start.text.length
            if (delta > 0 && text.cursor >= delta) text.text.substring(text.cursor - delta, text.cursor) else ""
        } else ""
        var undo = s.undo
        var redo = s.redo
        s.preInsert?.let { if (it.text != text.text) { undo = undo.push(it); redo = UndoStack() } }
        val last = if (rec.isNotEmpty()) ViChange(rec, inserted, s.visualExtent) else s.lastChange
        val ns = (r.modeState as ViState).copy(undo = undo, redo = redo, lastChange = last)
        return KeyResult(r.text, ns, r.consumed, r.effects)
    }

    private fun handleNormal(s: ViState, input: KeyInput, text: EditorText, field: FieldKind, clipboard: ClipboardPort): KeyResult {
        val idle = s.op == null && !s.pendingG && s.pendingFind == null && !s.pendingR
        if (idle && !input.cmd && !input.alt) {
            val ch = keyChar(input)
            when {
                input.ctrl && input.key == "r" -> return undoRedo(s, text, redo = true)
                !input.ctrl && ch == 'u' -> return undoRedo(s, text, redo = false)
                !input.ctrl && ch == '.' -> return dotRepeat(s, text, field, clipboard)
            }
        }
        val rec = s.recording + input
        val r = normal(s, input, text, field, clipboard)
        val rs = r.modeState as ViState
        val carried = rs.copy(undo = s.undo, redo = s.redo, lastChange = s.lastChange, recording = rec, preInsert = s.preInsert, insertStart = s.insertStart)
        return when {
            rs.mode == ViMode.INSERT -> KeyResult(r.text, carried.copy(preInsert = text, insertStart = r.text), r.consumed, r.effects)
            rs.pending -> KeyResult(r.text, carried, r.consumed, r.effects)
            r.text.text != text.text && r.consumed -> KeyResult(
                r.text,
                carried.copy(undo = s.undo.push(text), redo = UndoStack(), lastChange = ViChange(rec), recording = emptyList()),
                true, r.effects,
            )
            else -> KeyResult(r.text, carried.copy(recording = emptyList()), r.consumed, r.effects)
        }
    }

    private fun undoRedo(s: ViState, text: EditorText, redo: Boolean): KeyResult {
        var st = s.cleared().copy(recording = emptyList())
        var cur = text
        repeat(s.count ?: 1) {
            val src = if (redo) st.redo else st.undo
            val (prev, rest) = src.pop() ?: return@repeat
            val other = (if (redo) st.undo else st.redo).push(cur)
            st = if (redo) st.copy(redo = rest, undo = other) else st.copy(undo = rest, redo = other)
            cur = prev
        }
        return KeyResult(block(cur.text, normalPos(cur)), st, true)
    }

    private fun dotRepeat(s: ViState, text: EditorText, field: FieldKind, clipboard: ClipboardPort): KeyResult {
        val change = s.lastChange ?: return KeyResult(text, s.cleared().copy(recording = emptyList()), true)
        val keys = if (s.count != null) {
            s.count.toString().map { KeyInput(it.toString(), it) } + change.keys.dropWhile { keyChar(it)?.isDigit() == true }
        } else change.keys
        var st = s.cleared().copy(recording = emptyList(), preInsert = null, insertStart = null)
        var cur = text
        val fx = mutableListOf<KeyEffect>()
        if (change.visual != null) {
            val pos = normalPos(text)
            val (lo, hi) = synthesize(text.text, pos, change.visual)
            val r = visualOp(st, keyChar(keys[0]) ?: 'd', text.text, lo, hi, change.visual.linewise, field, clipboard)
            if (r != null) { st = r.modeState as ViState; cur = r.text; fx += r.effects }
        } else for (k in keys) {
            val r = normal(st, k, cur, field, clipboard)
            st = r.modeState as ViState; cur = r.text; fx += r.effects
        }
        if (st.mode == ViMode.INSERT) {
            val c = cur.cursor
            val nt = cur.text.substring(0, c) + change.insertText + cur.text.substring(c)
            val typed = EditorText(nt, c + change.insertText.length)
            val esc = insert(st, KeyInput(Keys.ESCAPE), typed)
            cur = esc.text; st = esc.modeState as ViState; fx += esc.effects
        }
        val changed = cur.text != text.text
        val ns = st.copy(
            undo = if (changed) s.undo.push(text) else s.undo,
            redo = if (changed) UndoStack() else s.redo,
            lastChange = ViChange(keys, change.insertText, change.visual),
            recording = emptyList(), preInsert = null, insertStart = null,
        )
        return KeyResult(cur, ns, true, fx)
    }

    private fun insert(s: ViState, input: KeyInput, text: EditorText): KeyResult {
        if (!isEscape(input)) return KeyResult(text, s, consumed = false)
        val t = text.text
        val c = text.cursor
        val pos = if (c > TextOps.lineStart(t, c)) c - 1 else c
        return KeyResult(block(t, pos), ViState(ViMode.NORMAL, lastFind = s.lastFind, register = s.register), consumed = true)
    }

    private fun normal(s: ViState, input: KeyInput, text: EditorText, field: FieldKind, clipboard: ClipboardPort): KeyResult {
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

        val total = (s.opCount ?: 1) * n
        val hasCount = s.count != null || s.opCount != null
        s.op?.let { op ->
            s.pendingFind?.let { kind ->
                if (ch == null) return none()
                val p = ViMotions.find(t, pos, kind, ch, total) ?: return none()
                return edit(s.cleared().copy(lastFind = ViFind(kind, ch)), t, pos, ViOperators.apply(op, ViOperators.findRange(kind, pos, p), t, pos))
            }
            if (s.pendingG) {
                if (ch != 'g') return none()
                val r = ViOperators.lineJump(t, pos, if (hasCount) total - 1 else 0)
                return edit(s.cleared(), t, pos, ViOperators.apply(op, r, t, pos))
            }
        }
        if (s.pendingR) {
            if (ch == null) return none()
            return edit(s.cleared(), t, pos, ViOperators.replace(t, pos, n, ch))
        }
        s.pendingFind?.let { kind ->
            if (ch == null) return none()
            val st = s.cleared().copy(lastFind = ViFind(kind, ch))
            val p = ViMotions.find(t, pos, kind, ch, n) ?: pos
            return done(p, st)
        }
        if (s.pendingG) {
            return if (ch == 'g') done(gotoLine(t, s.count?.minus(1) ?: 0)) else none()
        }

        val isDigit = ch != null && (ch in '1'..'9' || (ch == '0' && s.count != null))
        if (s.op != null && !isDigit) {
            val mch = when (input.key) {
                Keys.LEFT -> 'h'
                Keys.RIGHT -> 'l'
                Keys.UP -> 'k'
                Keys.DOWN -> 'j'
                Keys.HOME -> '0'
                Keys.END -> '$'
                else -> ch
            } ?: return none()
            return operatorKey(s, s.op, t, pos, mch, total, hasCount)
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
            'd', 'c', 'y' -> KeyResult(block(t, pos), s.cleared().copy(op = ch, opCount = s.count), true)
            'Y' -> doubledOp(s, t, pos, 'y', n)
            'x' -> opMotion(s, t, pos, 'd', 'l', n)
            'X' -> opMotion(s, t, pos, 'd', 'h', n)
            'D' -> opMotion(s, t, pos, 'd', '$', n)
            'C' -> opMotion(s, t, pos, 'c', '$', n)
            'r' -> KeyResult(block(t, pos), s.copy(pendingR = true), true)
            'J' -> if (field == FieldKind.TITLE) none() else edit(s.cleared(), t, pos, ViOperators.join(t, pos, n))
            '~' -> edit(s.cleared(), t, pos, ViOperators.tilde(t, pos, n))
            'p', 'P' -> paste(s, t, pos, n, ch == 'p', clipboard)
            'v' -> enterVisual(s, t, pos, ViMode.VISUAL)
            'V' -> enterVisual(s, t, pos, ViMode.VISUAL_LINE)
            'o' -> openLine(s, t, pos, field, below = true)
            'O' -> openLine(s, t, pos, field, below = false)
            else -> none()
        }
    }

    /** Turns an editing outcome into a result; a null [e] is a failed command that changes nothing. */
    private fun edit(s: ViState, t: String, pos: Int, e: ViEdit?): KeyResult {
        if (e == null) return KeyResult(block(t, pos), s.cleared(), true)
        val reg = e.register ?: s.register
        val fx = e.register?.let { listOf(KeyEffect.WriteClipboard(it.text)) } ?: emptyList()
        return if (e.insert) {
            KeyResult(EditorText(e.text, e.cursor), ViState(ViMode.INSERT, lastFind = s.lastFind, register = reg), true, fx)
        } else {
            KeyResult(block(e.text, e.cursor), s.cleared().copy(register = reg), true, fx)
        }
    }

    private fun opMotion(s: ViState, t: String, pos: Int, op: Char, ch: Char, n: Int): KeyResult {
        val r = ViOperators.motionRange(t, pos, ch, n, s.count != null, op, s.lastFind)
        return if (r == null) edit(s.cleared(), t, pos, null) else edit(s.cleared(), t, pos, ViOperators.apply(op, r, t, pos))
    }

    private fun doubledOp(s: ViState, t: String, pos: Int, op: Char, n: Int) =
        edit(s.cleared(), t, pos, ViOperators.apply(op, ViOperators.doubled(t, pos, n), t, pos))

    /** A key typed while an operator waits for its motion. */
    private fun operatorKey(s: ViState, op: Char, t: String, pos: Int, ch: Char, n: Int, hasCount: Boolean): KeyResult {
        val cleared = s.cleared()
        return when (ch) {
            op -> doubledOp(s, t, pos, op, n)
            'f', 'F', 't', 'T' -> KeyResult(block(t, pos), s.copy(pendingFind = ch), true)
            'g' -> KeyResult(block(t, pos), s.copy(pendingG = true), true)
            else -> {
                val r = ViOperators.motionRange(t, pos, ch, n, hasCount, op, s.lastFind)
                    ?: return KeyResult(block(t, pos), cleared, true)
                edit(cleared, t, pos, ViOperators.apply(op, r, t, pos))
            }
        }
    }

    /** The text `p` would put: the clipboard (taking the register's linewise flag when they match), else the register. */
    private fun pasteRegister(s: ViState, clipboard: ClipboardPort): ViRegister? {
        val clip = clipboard.read()
        return when {
            clip == null -> s.register
            s.register?.text == clip -> s.register
            else -> ViRegister(clip, clip.endsWith("\n"))
        }
    }

    private fun paste(s: ViState, t: String, pos: Int, n: Int, after: Boolean, clipboard: ClipboardPort): KeyResult {
        val reg = pasteRegister(s, clipboard) ?: return edit(s.cleared(), t, pos, null)
        if (reg.text.isEmpty()) return edit(s.cleared(), t, pos, null)
        return edit(s.cleared(), t, pos, ViOperators.paste(t, pos, n, after, reg))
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
        KeyResult(EditorText(t, p), ViState(ViMode.INSERT, lastFind = s.lastFind, register = s.register), true)

    private fun openLine(s: ViState, t: String, pos: Int, field: FieldKind, below: Boolean): KeyResult {
        if (field == FieldKind.TITLE) {
            val p = if (below) TextOps.lineEnd(t, pos) else TextOps.lineStart(t, pos)
            return enterInsert(s, t, p)
        }
        val at = if (below) TextOps.lineEnd(t, pos) else TextOps.lineStart(t, pos)
        val nt = t.substring(0, at) + "\n" + t.substring(at)
        return KeyResult(EditorText(nt, at + if (below) 1 else 0), ViState(ViMode.INSERT, lastFind = s.lastFind, register = s.register), true)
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

    // ---- Visual modes ----

    /** The field selection mirroring a Visual selection: the anchor end is the start, the head the cursor end. */
    private fun visualText(t: String, mode: ViMode, anchor: Int, head: Int): EditorText {
        if (mode == ViMode.VISUAL_LINE) {
            val lo = TextOps.lineStart(t, minOf(anchor, head))
            val hiEnd = TextOps.lineEnd(t, maxOf(anchor, head))
            val hi = minOf(hiEnd + 1, t.length)
            return if (head >= anchor) EditorText(t, lo, hi) else EditorText(t, hi, lo)
        }
        return if (head >= anchor) EditorText(t, anchor, minOf(head + 1, t.length))
        else EditorText(t, minOf(anchor + 1, t.length), head)
    }

    private fun enterVisual(s: ViState, t: String, pos: Int, mode: ViMode): KeyResult {
        val st = s.cleared().copy(mode = mode, anchor = pos, head = pos)
        return KeyResult(visualText(t, mode, pos, pos), st, true)
    }

    private fun leaveVisual(s: ViState, t: String, head: Int, effects: List<KeyEffect> = emptyList()): KeyResult {
        val st = ViState(ViMode.NORMAL, lastFind = s.lastFind, register = s.register, undo = s.undo, redo = s.redo, lastChange = s.lastChange)
        return KeyResult(block(t, ViMotions.clamp(t, head)), st, true, effects)
    }

    private fun extentOf(t: String, lo: Int, hi: Int, linewise: Boolean): ViExtent {
        val lines = t.substring(lo, hi).count { it == '\n' } + 1
        return ViExtent(linewise, lines, if (lines == 1) hi - lo + 1 else hi - TextOps.lineStart(t, hi) + 1)
    }

    /** The inclusive `[lo, hi]` a repeated Visual change covers when started at [pos]. */
    private fun synthesize(t: String, pos: Int, e: ViExtent): Pair<Int, Int> {
        var h = pos
        repeat(e.lines - 1) { h = TextOps.lineDown(t, h, 0) }
        if (e.linewise) return pos to h
        val ls = if (e.lines == 1) pos else TextOps.lineStart(t, h)
        val hi = minOf(ls + e.chars - 1, maxOf(TextOps.lineEnd(t, h) - 1, ls))
        return pos to maxOf(hi, pos)
    }

    private val visualOps = "dxXDyYcCSRJ~uU><pP"
    private val visualMotions = "hjkl wWbBeE0^\$Ggf FtT;,".replace(" ", "") + " "

    private fun handleVisual(s: ViState, input: KeyInput, text: EditorText, field: FieldKind, clipboard: ClipboardPort): KeyResult {
        val t = text.text
        val anchor = s.anchor.coerceIn(0, t.length)
        val head = s.head.coerceIn(0, t.length)
        val s0 = s.copy(anchor = anchor, head = head)
        if (input.cmd || input.alt) return KeyResult(text, s0, false)
        val mid = s.pendingG || s.pendingFind != null
        val ch = keyChar(input)
        fun stay(st: ViState = s0.cleared()) = KeyResult(visualText(t, st.mode, st.anchor, st.head), st, true)

        if (!mid) {
            if (isEscape(input)) return leaveVisual(s0, t, head)
            if (input.key == Keys.TAB) return KeyResult(text, s0, false)
            if (!input.ctrl && ch != null) {
                val lo = minOf(anchor, head)
                val hi = maxOf(anchor, head)
                when {
                    ch == 'v' -> return if (s.mode == ViMode.VISUAL) leaveVisual(s0, t, head) else stay(s0.cleared().copy(mode = ViMode.VISUAL))
                    ch == 'V' -> return if (s.mode == ViMode.VISUAL_LINE) leaveVisual(s0, t, head) else stay(s0.cleared().copy(mode = ViMode.VISUAL_LINE))
                    ch == 'o' -> return stay(s0.cleared().copy(anchor = head, head = anchor))
                    ch in visualOps -> {
                        val lw = s.mode == ViMode.VISUAL_LINE || ch in "XDYCSR"
                        val key = KeyInput(ch.toString(), ch)
                        val r = visualOp(s0, ch, t, lo, hi, lw, field, clipboard) ?: return leaveVisual(s0, t, head)
                        val rs = r.modeState as ViState
                        val base = rs.copy(undo = s.undo, redo = s.redo, lastChange = s.lastChange, recording = emptyList(), preInsert = null, insertStart = null)
                        val ext = extentOf(t, lo, hi, lw)
                        return when {
                            rs.mode == ViMode.INSERT -> KeyResult(
                                r.text,
                                base.copy(recording = listOf(key), preInsert = text, insertStart = r.text, visualExtent = ext),
                                true, r.effects,
                            )
                            r.text.text != t -> KeyResult(
                                r.text,
                                base.copy(undo = s.undo.push(text), redo = UndoStack(), lastChange = ViChange(listOf(key), "", ext)),
                                true, r.effects,
                            )
                            else -> KeyResult(r.text, base, true, r.effects)
                        }
                    }
                }
            }
            val named = input.key in setOf(Keys.LEFT, Keys.RIGHT, Keys.UP, Keys.DOWN, Keys.HOME, Keys.END, Keys.BACKSPACE)
            val motionKey = ch != null && !input.ctrl && (ch in '0'..'9' || ch in visualMotions)
            if (!named && !motionKey) return stay(s0.cleared())
        }

        // Motions (with counts, `g`, `f`...) reuse the Normal-mode parser on the cursor.
        val r = normal(s0.copy(mode = ViMode.NORMAL), input, block(t, head), field, clipboard)
        val rs = r.modeState as ViState
        val newHead = if (r.text.text == t) normalPos(r.text) else head
        val ns = rs.copy(mode = s.mode, anchor = anchor, head = newHead)
        return KeyResult(visualText(t, s.mode, anchor, newHead), ns, true, r.effects)
    }

    /** Runs Visual operator [ch] over the inclusive span [lo]..[hi]; null when it cannot apply. */
    private fun visualOp(s: ViState, ch: Char, t: String, lo: Int, hi: Int, lw: Boolean, field: FieldKind, clipboard: ClipboardPort): KeyResult? {
        val base = s.cleared().copy(mode = ViMode.NORMAL, anchor = 0, head = 0)
        val r = if (lw) ViRange(lo, hi, true) else ViRange(lo, minOf(hi + 1, t.length))
        return when (ch) {
            'd', 'x', 'X', 'D' -> edit(base, t, lo, ViOperators.apply('d', r, t, lo))
            'y', 'Y' -> edit(base, t, lo, ViOperators.apply('y', r, t, lo))
            'c', 'C', 'S', 'R' -> edit(base, t, lo, ViOperators.apply('c', r, t, lo))
            '>', '<' -> edit(base, t, lo, ViOperators.indent(t, ViRange(lo, hi), ch == '<'))
            '~', 'u', 'U' -> edit(base, t, lo, ViOperators.caseChange(t, r, ch))
            'J' -> if (field == FieldKind.TITLE) null else edit(base, t, lo, ViOperators.join(t, lo, t.substring(lo, hi).count { it == '\n' } + 1))
            'p', 'P' -> {
                val reg = pasteRegister(s, clipboard)?.takeIf { it.text.isNotEmpty() } ?: return edit(base, t, lo, null)
                edit(base, t, lo, ViOperators.replaceSelection(t, r, reg))
            }
            else -> null
        }
    }
}
