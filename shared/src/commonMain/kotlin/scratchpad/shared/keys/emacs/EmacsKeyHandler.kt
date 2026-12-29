package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.ClipboardPort
import scratchpad.shared.keys.DEFAULT_PAGE_LINES
import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.KeyEffect
import scratchpad.shared.keys.KeyHandler
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.KeyResult
import scratchpad.shared.keys.Keys
import scratchpad.shared.keys.ModeState
import scratchpad.shared.keys.SearchView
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
    /** Pending prefix key: 'x' after C-x, 'z' after M-z (waiting for the char to zap to). */
    val prefix: Char? = null,
    /** Recent kills, newest first; M-y cycles through them after a yank. */
    val killRing: List<String> = emptyList(),
    /** Span (start, end) of the last yank and the ring index it used, while M-y is valid. */
    val yankStart: Int? = null,
    val yankEnd: Int = 0,
    val yankIndex: Int = 0,
    /** Pending numeric prefix magnitude (C-u / M-digit), null when none is pending. */
    val count: Int? = null,
    val countNegative: Boolean = false,
    /** True once explicit digits were entered (C-u then multiplies no more). */
    val countDigits: Boolean = false,
    /** Active incremental search, null when not searching. */
    val search: EmacsSearch? = null,
    /** The last [SEARCH_LIST_SIZE] search strings, newest first, without duplicates. */
    val searches: List<String> = emptyList(),
    /**
     * Inactive mark: where the last search began. Never highlighted ([markAnchor] ignores it); only
     * C-x C-x uses it, when there is no active mark.
     */
    val inactiveMark: Int? = null,
) : ModeState {
    /** String of the last search in this field, repeated by C-s / C-r on an empty string. */
    val lastSearch: String? get() = searches.firstOrNull()

    /** Searches to recall: the shared list [shared] (newest first) followed by this field's own, without duplicates. */
    fun searchList(shared: List<String>): List<String> =
        if (shared.isEmpty()) searches else (shared + searches).distinct().take(SEARCH_LIST_SIZE)

    fun withSearch(q: String): EmacsState =
        if (q.isEmpty()) this else copy(searches = (listOf(q) + searches.filter { it != q }).take(SEARCH_LIST_SIZE))

    override fun markAnchor(): Int? = mark

    override fun searchView(text: String): SearchView? = search?.view(text)
}

private const val KILL_RING_SIZE = 10
const val SEARCH_LIST_SIZE = 16

/**
 * Moves offset [off] across the edit that turned [old] into [new]: unchanged when the edit is wholly
 * after it, shifted by the length change when wholly before, moved to the start of the edit when it
 * covers it. The result stays within [new].
 */
internal fun shiftOffset(off: Int, old: String, new: String): Int {
    if (old == new) return off.coerceIn(0, new.length)
    val max = minOf(old.length, new.length)
    var p = 0
    while (p < max && old[p] == new[p]) p++
    var q = 0
    while (q < max - p && old[old.length - 1 - q] == new[new.length - 1 - q]) q++
    val r = when {
        off <= p -> off
        off >= old.length - q -> off + (new.length - old.length)
        else -> p
    }
    return r.coerceIn(0, new.length)
}

private fun EmacsState.shiftedInactive(old: String, new: String): EmacsState =
    if (inactiveMark == null) this else copy(inactiveMark = shiftOffset(inactiveMark, old, new))

private val MODIFIER_KEYS = setOf(
    "ctrlleft", "ctrlright", "shiftleft", "shiftright", "altleft", "altright", "metaleft", "metaright",
    "capslock", "numlock", "scrolllock",
)

/** Emacs keymap. Meta is [KeyInput.alt] (Option on macOS). */
object EmacsKeyHandler : KeyHandler {
    override fun initialState(field: FieldKind, isNewItem: Boolean): ModeState = EmacsState()

    override fun onTextChanged(state: ModeState, old: EditorText, new: EditorText): ModeState {
        val st = state as? EmacsState ?: EmacsState()
        if (old.text == new.text) return st.copy(typing = false)
        if (st.search != null) {
            val ending = st.copy(
                search = null,
                inactiveMark = if (st.mark == null && st.search.cursor != st.search.origin) st.search.origin else st.inactiveMark,
            ).withSearch(st.search.string)
            return onTextChanged(ending, old, new)
        }
        return changed(st.shiftedInactive(old.text, new.text), old, new)
    }

    private fun changed(st: EmacsState, old: EditorText, new: EditorText): ModeState {
        val insert = new.text.length > old.text.length && !new.hasSelection
        return if (insert && st.typing) st.copy(mark = null, prefix = null, yankStart = null)
        else st.copy(
            undo = st.undo.push(old), mark = null, typing = insert, killText = null, goalColumn = null,
            prefix = null, yankStart = null,
        )
    }

    override fun interrupted(state: ModeState): ModeState =
        (state as? EmacsState)?.takeIf { it.search != null }?.let { st ->
            val sr = st.search!!
            st.copy(
                search = null,
                inactiveMark = if (st.mark == null && sr.cursor != sr.origin) sr.origin else st.inactiveMark,
            )
        } ?: state

    override fun handle(
        state: ModeState,
        input: KeyInput,
        text: EditorText,
        field: FieldKind,
        clipboard: ClipboardPort,
    ): KeyResult {
        val r = handleInner(state, input, text, field, clipboard)
        val rs = r.modeState as? EmacsState ?: return r
        if (rs.inactiveMark == null || r.text.text == text.text) return r
        return KeyResult(r.text, rs.shiftedInactive(text.text, r.text.text), r.consumed, r.effects)
    }

    private fun handleInner(
        state: ModeState,
        input: KeyInput,
        text: EditorText,
        field: FieldKind,
        clipboard: ClipboardPort,
    ): KeyResult {
        val st = state as? EmacsState ?: EmacsState()
        if (input.key in MODIFIER_KEYS) return KeyResult(text, state, false)
        if (st.search != null) return handleSearch(st, st.search, input, text, field, clipboard)
        if (st.prefix == null && !input.cmd) {
            val pending = st.count != null
            val digit = input.key.singleOrNull()?.takeIf { it in '0'..'9' && !input.shift && !input.ctrl }
            val isMinus = input.key == "-" && !input.shift && input.char != '_'
            fun keepWith(c: Int, neg: Boolean, digits: Boolean) =
                KeyResult(
                    text,
                    st.copy(
                        killText = null, typing = false, yankStart = null,
                        count = c, countNegative = neg, countDigits = digits,
                    ),
                    true,
                )
            fun extend(d: Int): KeyResult {
                val cur = if (st.countDigits) st.count!! else 0
                return keepWith((cur * 10 + d).coerceAtMost(1_000_000), st.countNegative, true)
            }
            when {
                input.ctrl && !input.alt && input.key == "u" ->
                    return if (!pending) keepWith(4, false, false)
                    else if (st.countDigits) keepWith(st.count!!, st.countNegative, true)
                    else keepWith((st.count!! * 4).coerceAtMost(1_000_000), st.countNegative, false)
                digit != null && input.alt && !input.ctrl -> return extend(digit - '0')
                digit != null && pending && !input.alt -> return extend(digit - '0')
                isMinus && input.alt && !input.ctrl ->
                    return if (pending && !st.countDigits) keepWith(st.count!!, !st.countNegative, false)
                    else if (!pending) keepWith(1, true, false)
                    else return handleKey(state, input, text, field, clipboard, 1)
                isMinus && pending && !st.countDigits && !input.alt && !input.ctrl ->
                    return keepWith(st.count!!, !st.countNegative, false)
            }
            if (pending) {
                val n = if (st.countNegative) -st.count!! else st.count!!
                return handleKey(state, input, text, field, clipboard, n)
            }
        }
        return handleKey(state, input, text, field, clipboard, 1)
    }

    /** Every key while an incremental search is active; other keys end it at the match and run as usual. */
    private fun handleSearch(
        st: EmacsState,
        sr: EmacsSearch,
        input: KeyInput,
        text: EditorText,
        field: FieldKind,
        clipboard: ClipboardPort,
    ): KeyResult {
        val s = text.text
        fun at(n: EmacsSearch) = text.copy(selectionStart = n.cursor, selectionEnd = n.cursor)
        fun upd(n: EmacsSearch) = KeyResult(at(n), st.copy(search = n), true)
        val endedNoSave = st.copy(
            inactiveMark = if (st.mark == null && sr.cursor != sr.origin) sr.origin else st.inactiveMark,
            search = null, killText = null, goalColumn = null,
            typing = false, prefix = null, yankStart = null, count = null, countNegative = false, countDigits = false,
        )
        val ended = endedNoSave.withSearch(sr.string)
        val key = input.key
        val noMods = !input.ctrl && !input.alt && !input.cmd
        val ctrlOnly = input.ctrl && !input.alt && !input.cmd
        val ch = input.char ?: if (key == Keys.SPACE) ' ' else null
        val list = st.searchList(text.recentSearches)
        fun remembering(r: KeyResult) =
            if (sr.string.isEmpty()) r
            else KeyResult(r.text, r.modeState, r.consumed, r.effects + KeyEffect.RememberSearch(sr.string))
        return when {
            ctrlOnly && (key == "s" || key == "r") -> upd(sr.repeat(key == "s", s, list.firstOrNull()))
            ctrlOnly && key == "g" -> {
                val back = sr.dropFailing()
                if (back != null) upd(back)
                else remembering(KeyResult(text.copy(selectionStart = sr.origin, selectionEnd = sr.origin), endedNoSave.copy(inactiveMark = st.inactiveMark), true))
            }
            ctrlOnly && key == "w" -> upd(sr.addWord(s))
            ctrlOnly && key == "y" -> clipboard.read()?.takeIf { it.isNotEmpty() }?.let { upd(sr.add(it, s)) } ?: KeyResult(text, st, true)
            input.alt && !input.ctrl && !input.cmd && key == "c" -> upd(sr.toggleCase(s))
            input.alt && !input.ctrl && !input.cmd && (key == "p" || key == "n") ->
                sr.recall(key == "p", list, s)?.let(::upd) ?: KeyResult(text, st, true)
            noMods && key == Keys.BACKSPACE -> sr.back()?.let(::upd) ?: KeyResult(text, st, true)
            noMods && (key == Keys.ENTER || key == Keys.ESCAPE) -> remembering(KeyResult(at(sr), ended, true))
            noMods && ch != null && !ch.isISOControl() -> upd(sr.type(ch, s))
            else -> remembering(handleInner(ended, input, at(sr), field, clipboard))
        }
    }

    private fun handleKey(
        state: ModeState,
        input: KeyInput,
        text: EditorText,
        field: FieldKind,
        clipboard: ClipboardPort,
        n: Int,
    ): KeyResult {
        val st = state as? EmacsState ?: EmacsState()
        val s = text.text
        val pos = text.cursor

        val mark = st.mark
        // Everything transient is cleared; the undo stack and kill ring survive.
        val base = st.copy(killText = null, goalColumn = null, mark = null, typing = false, prefix = null, yankStart = null,
            count = null, countNegative = false, countDigits = false)
        val keep = base.copy(mark = mark)

        fun ring(piece: String, append: Boolean): List<String> =
            if (append && st.killRing.isNotEmpty()) listOf(piece) + st.killRing.drop(1)
            else (listOf(piece) + st.killRing).take(KILL_RING_SIZE)

        fun move(to: Int, goal: Int? = null) =
            KeyResult(EditorText(s, to), keep.copy(goalColumn = goal), true)

        /** C-v / M-v: about a screenful down or up, two lines of overlap, edge of the text at the last page. */
        fun page(dir: Int): KeyResult {
            val visual = text.visual
            val edge = if (dir > 0) s.length else 0
            if (visual == null) {
                var cur = pos
                val col = st.goalColumn ?: (pos - TextOps.lineStart(s, pos))
                repeat(DEFAULT_PAGE_LINES) {
                    if (cur != edge) {
                        val next = if (dir > 0) TextOps.lineDown(s, cur, col) else TextOps.lineUp(s, cur, col)
                        cur = if (next == cur) edge else next
                    }
                }
                return move(cur, col)
            }
            var cur = pos
            var goal = st.goalColumn
            repeat(maxOf(1, visual.pageLines - 2)) {
                if (cur != edge) {
                    val (to, gx) = visual.moveVertical(cur, dir, goal)
                    goal = gx
                    cur = if (to == cur) edge else to
                }
            }
            return move(cur, goal)
        }

        fun edit(newText: String, cursor: Int) =
            KeyResult(EditorText(newText, cursor), base.copy(undo = st.undo.push(text)), true)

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
                base.copy(killText = acc, undo = st.undo.push(text), killRing = ring(acc, st.killText != null)),
                true,
                listOf(KeyEffect.WriteClipboard(acc)),
            )
        }

        fun copyRegion(): KeyResult {
            val r = region() ?: return KeyResult(text, keep.copy(mark = null), true)
            return KeyResult(
                EditorText(s, pos), base.copy(killRing = ring(s.substring(r.first, r.second), false)), true,
                listOf(KeyEffect.WriteClipboard(s.substring(r.first, r.second))),
            )
        }

        fun killRegion(): KeyResult {
            val r = region() ?: return KeyResult(text, keep.copy(mark = null), true)
            return KeyResult(
                EditorText(s.removeRange(r.first, r.second), r.first),
                base.copy(undo = st.undo.push(text), killRing = ring(s.substring(r.first, r.second), false)), true,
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

        fun select(anchor: Int, to: Int) =
            KeyResult(EditorText(s, to), keep.copy(mark = anchor), true)

        fun transposeWords(): KeyResult {
            val e2 = TextOps.emacsWordForward(s, pos)
            val s2 = TextOps.emacsWordBackward(s, e2)
            val s1 = TextOps.emacsWordBackward(s, s2)
            val e1 = TextOps.emacsWordForward(s, s1)
            if (e2 <= s2 || s2 <= s1 || e1 > s2 || !s[s1].isLetterOrDigit()) return KeyResult(text, keep, true)
            val swapped = s.substring(0, s1) + s.substring(s2, e2) + s.substring(e1, s2) + s.substring(s1, e1) + s.substring(e2)
            return edit(swapped, e2)
        }

        fun yank(): KeyResult {
            val clip = clipboard.read()
            if (clip.isNullOrEmpty()) return KeyResult(text, keep, true)
            val r = region()
            val a = r?.first ?: pos
            val b = r?.second ?: pos
            val ringNow = if (st.killRing.firstOrNull() == clip) st.killRing else (listOf(clip) + st.killRing).take(KILL_RING_SIZE)
            return KeyResult(
                EditorText(s.substring(0, a) + clip + s.substring(b), a + clip.length),
                base.copy(
                    undo = st.undo.push(text), killRing = ringNow,
                    yankStart = a, yankEnd = a + clip.length, yankIndex = 0,
                ),
                true,
            )
        }

        fun yankPop(): KeyResult {
            val start = st.yankStart
            if (start == null || st.killRing.size < 2) return KeyResult(text, keep, true)
            val idx = (st.yankIndex + 1) % st.killRing.size
            val piece = st.killRing[idx]
            return KeyResult(
                EditorText(s.substring(0, start) + piece + s.substring(st.yankEnd), start + piece.length),
                base.copy(
                    undo = st.undo, killRing = st.killRing,
                    yankStart = start, yankEnd = start + piece.length, yankIndex = idx,
                ),
                true,
            )
        }

        fun words(forward: Boolean): KeyResult {
            var cur = pos
            val fwd = forward == (n >= 0)
            repeat(kotlin.math.abs(n)) {
                cur = if (fwd) TextOps.spaceWordForward(s, cur) else TextOps.spaceWordBackward(s, cur)
            }
            return move(cur)
        }

        fun lines(down: Boolean): KeyResult {
            val dir = if (down == (n >= 0)) 1 else -1
            val visual = text.visual
            var cur = pos
            var goal = st.goalColumn
            if (visual != null) {
                repeat(kotlin.math.abs(n)) {
                    val (to, gx) = visual.moveVertical(cur, dir, goal)
                    cur = to; goal = gx
                }
                return move(cur, goal)
            }
            val col = goal ?: (pos - TextOps.lineStart(s, pos))
            repeat(kotlin.math.abs(n)) {
                cur = if (dir > 0) TextOps.lineDown(s, cur, col) else TextOps.lineUp(s, cur, col)
            }
            return move(cur, col)
        }

        // Second key of a C-x or M-z sequence.
        when (st.prefix) {
            'x' -> {
                val k = input.key
                return when {
                    input.key == "g" && input.ctrl -> KeyResult(text, keep, true)
                    input.ctrl && !input.alt && k == "x" ->
                        if (mark == null) {
                            val im = st.inactiveMark
                            if (im == null) KeyResult(text, keep, true)
                            else KeyResult(EditorText(s, im.coerceIn(0, s.length)), keep.copy(mark = pos, inactiveMark = null), true)
                        } else KeyResult(EditorText(s, mark), keep.copy(mark = pos), true)
                    !input.ctrl && !input.alt && k == "h" -> select(0, s.length)
                    k == "u" -> {
                        val (prev, rest) = st.undo.pop() ?: return KeyResult(text, keep, true)
                        KeyResult(prev, base.copy(undo = rest), true)
                    }
                    else -> KeyResult(text, keep, true)
                }
            }
            'z' -> {
                val ch = input.char
                if (ch == null || input.ctrl || input.alt) return KeyResult(text, keep, true)
                val at = s.indexOf(ch, pos)
                return if (at < 0) KeyResult(text, keep, true) else kill(pos, at + 1, false)
            }
        }

        val plainChar = input.char != null && !input.ctrl && !input.alt
        val passthrough = KeyResult(text, keep.copy(typing = plainChar && st.typing), false)
        if (input.cmd) return KeyResult(text, keep, false)

        // With a mark active, plain arrow keys act as C-b C-f C-p C-n C-a C-e so the region extends.
        if (mark != null && !input.ctrl && !input.alt && !input.shift) {
            val equiv = when (input.key) {
                Keys.LEFT -> "b"
                Keys.RIGHT -> "f"
                Keys.UP -> "p"
                Keys.DOWN -> "n"
                Keys.HOME -> "a"
                Keys.END -> "e"
                else -> null
            }
            if (equiv != null) return handleInner(state, KeyInput(equiv, null, ctrl = true), text, field, clipboard)
        }

        if (input.ctrl && input.alt && (input.key == "f" || input.key == "b")) {
            val fwd = (input.key == "f") == (n >= 0)
            var cur = pos
            repeat(kotlin.math.abs(n)) {
                cur = if (fwd) TextOps.sexpForward(s, cur) else TextOps.sexpBackward(s, cur)
            }
            return move(cur)
        }
        if (input.alt && !input.ctrl) {
            val ch = input.char
            return when {
                input.key == "f" || input.key == Keys.RIGHT -> words(true)
                input.key == "b" || input.key == Keys.LEFT -> words(false)
                input.key == "a" -> move(TextOps.sentenceStart(s, pos))
                input.key == "e" -> move(TextOps.sentenceEnd(s, pos))
                input.key == "m" -> move(TextOps.lineIndentEnd(s, pos))
                input.key == "d" -> kill(pos, TextOps.emacsWordForward(s, pos), false)
                input.key == Keys.BACKSPACE -> kill(TextOps.emacsWordBackward(s, pos), pos, true)
                input.key == "u" -> caseWord { it.uppercase() }
                input.key == "l" -> caseWord { it.lowercase() }
                input.key == "c" -> caseWord(::capitalize)
                ch == '<' || (input.key == "," && input.shift) -> move(0)
                ch == '>' || (input.key == "." && input.shift) -> move(s.length)
                input.key == "v" -> if (field == FieldKind.TITLE) KeyResult(text, keep, true) else page(-1)
                input.key == "w" -> copyRegion()
                input.key == "y" -> yankPop()
                input.key == "t" -> transposeWords()
                input.key == "h" -> select(TextOps.paragraphStart(s, pos), TextOps.paragraphEnd(s, pos))
                ch == '{' || (input.key == "[" && input.shift) -> move(TextOps.paragraphStart(s, pos))
                ch == '}' || (input.key == "]" && input.shift) -> move(TextOps.paragraphEnd(s, pos))
                ch == '@' || (input.key == "2" && input.shift) -> select(pos, TextOps.emacsWordForward(s, pos))
                input.key == "z" -> KeyResult(text, keep.copy(prefix = 'z'), true)
                else -> KeyResult(text, keep, false)
            }
        }

        if (input.ctrl && !input.alt) {
            val isUndo = input.key == "/" || input.key == "_" || (input.key == "-" && input.shift)
            if (isUndo) {
                val (prev, rest) = st.undo.pop() ?: return KeyResult(text, keep, true)
                return KeyResult(prev, base.copy(undo = rest), true)
            }
            return when (input.key) {
                Keys.SPACE, "@", "2" -> if (input.key == "2" && !input.shift) KeyResult(text, keep, true)
                    else KeyResult(EditorText(s, pos), keep.copy(mark = pos), true)
                "g" -> KeyResult(EditorText(s, pos), base, true)
                "x" -> KeyResult(text, keep.copy(prefix = 'x'), true)
                "o", "j" -> {
                    if (field == FieldKind.TITLE) KeyResult(text, keep, true)
                    else {
                        val nl = s.substring(0, pos) + "\n" + s.substring(pos)
                        edit(nl, if (input.key == "j") pos + 1 else pos)
                    }
                }
                "s", "r" -> {
                    val sr = EmacsSearch(forward = input.key == "s", origin = pos, cursor = pos)
                    KeyResult(EditorText(s, pos), keep.copy(search = sr), true)
                }
                "w" -> killRegion()
                "y" -> yank()
                Keys.RIGHT -> move(TextOps.emacsWordForward(s, pos))
                Keys.LEFT -> move(TextOps.emacsWordBackward(s, pos))
                Keys.HOME -> move(0)
                Keys.END -> move(s.length)
                "f" -> move((pos.toLong() + n).coerceIn(0, s.length.toLong()).toInt())
                "b" -> move((pos.toLong() - n).coerceIn(0, s.length.toLong()).toInt())
                "a" -> move(TextOps.lineStart(s, pos))
                "e" -> move(TextOps.lineEnd(s, pos))
                "n", "p" -> {
                    if (field == FieldKind.TITLE) return KeyResult(text, keep, true)
                    lines(input.key == "n")
                }
                "v" -> {
                    if (field == FieldKind.TITLE) return KeyResult(text, keep, true)
                    page(1)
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

        // Shift is ignored on Enter; plain Enter stays with the text field.
        if (input.key == Keys.ENTER && input.shift && !input.ctrl && !input.alt && field == FieldKind.BODY) {
            val a = minOf(text.selectionStart, text.selectionEnd)
            val b = maxOf(text.selectionStart, text.selectionEnd)
            return edit(s.substring(0, a) + "\n" + s.substring(b), a + 1)
        }

        return passthrough
    }
}
