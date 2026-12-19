package scratchpad.shared.keys.vi

import scratchpad.shared.keys.TextOps

/** The single unnamed register: [linewise] text always ends with a newline. */
data class ViRegister(val text: String, val linewise: Boolean)

/** A span `[start, end)` an operator acts on; a linewise span covers whole lines. */
class ViRange(val start: Int, val end: Int, val linewise: Boolean = false)

/** The outcome of an editing command. [register] is set when it yanked or deleted (and so writes the clipboard). */
class ViEdit(
    val text: String,
    val cursor: Int,
    val insert: Boolean = false,
    val register: ViRegister? = null,
)

/** Pure vi operators, motions-as-ranges, and the editing commands built on them. */
object ViOperators {
    fun findRange(kind: Char, pos: Int, target: Int) =
        if (kind == 'f' || kind == 't') ViRange(pos, target + 1) else ViRange(target, pos)

    /** The range of `gg` / `G`-style jumps to a line (zero-based), linewise. */
    fun lineJump(t: String, pos: Int, line: Int): ViRange {
        val off = ViMotions.lineOffset(t, line)
        return ViRange(minOf(pos, off), maxOf(pos, off), true)
    }

    /** `dd` / `cc` / `yy` over [n] lines. */
    fun doubled(t: String, pos: Int, n: Int): ViRange {
        var p = pos
        repeat(n - 1) { p = TextOps.lineDown(t, p, 0) }
        return ViRange(pos, p, true)
    }

    /** The range [op] covers for the motion key [ch]; null when the motion fails. */
    fun motionRange(t: String, pos: Int, ch: Char, n: Int, hasCount: Boolean, op: Char, lastFind: ViFind?): ViRange? {
        val len = t.length
        val lineEnd = TextOps.lineEnd(t, pos)
        return when (ch) {
            'h' -> ViMotions.left(t, pos, n).let { if (it == pos) null else ViRange(it, pos) }
            'l', ' ' -> minOf(pos + n, lineEnd).let { if (it <= pos) null else ViRange(pos, it) }
            'w', 'W' -> {
                val big = ch == 'W'
                if (op == 'c' && pos < len && !t[pos].isWhitespace()) {
                    var e = TextOps.wordEnd(t, pos - 1, big)
                    repeat(n - 1) { e = TextOps.wordEnd(t, e, big) }
                    return ViRange(pos, minOf(e + 1, len))
                }
                var p = pos
                for (i in 0 until n) {
                    val q = TextOps.nextWordStart(t, p, big)
                    if (q == p) break
                    val le = TextOps.lineEnd(t, p)
                    p = if (i == n - 1 && q > le) le else q
                }
                ViRange(pos, p)
            }
            'b', 'B' -> ViMotions.wordBack(t, pos, n, ch == 'B').let { if (it == pos) null else ViRange(it, pos) }
            'e', 'E' -> {
                var p = pos
                repeat(n) { p = TextOps.wordEnd(t, p, ch == 'E') }
                ViRange(pos, minOf(p + 1, len))
            }
            '0' -> TextOps.lineStart(t, pos).let { if (it == pos) null else ViRange(it, pos) }
            '^' -> ViMotions.firstNonBlank(t, pos).let { ViRange(minOf(it, pos), maxOf(it, pos)) }
            '$' -> {
                var p = pos
                repeat(n - 1) { p = TextOps.lineDown(t, p, 0) }
                ViRange(pos, TextOps.lineEnd(t, p))
            }
            'G' -> lineJump(t, pos, if (hasCount) n - 1 else Int.MAX_VALUE)
            'j', 'k' -> {
                val q = ViMotions.vertical(t, pos, if (ch == 'j') n else -n, pos - TextOps.lineStart(t, pos))
                if (TextOps.lineStart(t, q) == TextOps.lineStart(t, pos)) null
                else ViRange(minOf(pos, q), maxOf(pos, q), true)
            }
            ';', ',' -> {
                val f = lastFind ?: return null
                val kind = if (ch == ',') ViMotions.reverse(f.kind) else f.kind
                ViMotions.find(t, pos, kind, f.target, n, repeated = true)?.let { findRange(kind, pos, it) }
            }
            else -> null
        }
    }

    /** Applies operator [op] (`d`, `c` or `y`) to [r]. */
    fun apply(op: Char, r: ViRange, t: String, pos: Int): ViEdit {
        if (r.linewise) {
            val ls = TextOps.lineStart(t, r.start)
            val le = TextOps.lineEnd(t, r.end)
            val reg = ViRegister(t.substring(ls, le) + "\n", true)
            return when (op) {
                'y' -> {
                    val col = pos - TextOps.lineStart(t, pos)
                    val p = if (ls < TextOps.lineStart(t, pos)) ViMotions.clamp(t, ls + col) else pos
                    ViEdit(t, p, register = reg)
                }
                'c' -> ViEdit(t.substring(0, ls) + t.substring(le), ls, insert = true, register = reg)
                else -> {
                    var from = ls
                    val to = if (le < t.length) le + 1 else le
                    if (to == t.length && ls > 0) from = ls - 1
                    val nt = t.substring(0, from) + t.substring(to)
                    val p = ViMotions.firstNonBlank(nt, TextOps.lineStart(nt, minOf(from, nt.length)))
                    ViEdit(nt, p, register = reg)
                }
            }
        }
        val s = r.start
        val e = r.end
        val reg = if (e > s) ViRegister(t.substring(s, e), false) else null
        return when (op) {
            'y' -> ViEdit(t, ViMotions.clamp(t, s), register = reg)
            'c' -> ViEdit(t.substring(0, s) + t.substring(e), s, insert = true, register = reg)
            else -> {
                val nt = t.substring(0, s) + t.substring(e)
                ViEdit(nt, ViMotions.clamp(nt, s), register = reg)
            }
        }
    }

    /** `r`: replace [n] characters with [ch]; null when the line has fewer. */
    fun replace(t: String, pos: Int, n: Int, ch: Char): ViEdit? {
        if (pos + n > TextOps.lineEnd(t, pos)) return null
        return ViEdit(t.substring(0, pos) + ch.toString().repeat(n) + t.substring(pos + n), pos + n - 1)
    }

    /** `J`: join [n] lines (at least two) with a single space. */
    fun join(t0: String, pos: Int, n: Int): ViEdit? {
        var t = t0
        val ls = TextOps.lineStart(t, pos)
        var cursor = pos
        var done = false
        repeat(maxOf(n, 2) - 1) {
            val le = TextOps.lineEnd(t, ls)
            if (le >= t.length) return@repeat
            var k = le + 1
            val nextEnd = TextOps.lineEnd(t, k)
            while (k < nextEnd && (t[k] == ' ' || t[k] == '\t')) k++
            val space = k < nextEnd && le > ls && t[k] != ')' && t[le - 1] != ' ' && t[le - 1] != '\t'
            t = t.substring(0, le) + (if (space) " " else "") + t.substring(k)
            cursor = le
            done = true
        }
        return if (done) ViEdit(t, ViMotions.clamp(t, cursor)) else null
    }

    /** `~`: toggle case of [n] characters and advance. */
    fun tilde(t: String, pos: Int, n: Int): ViEdit? {
        val e = minOf(pos + n, TextOps.lineEnd(t, pos))
        if (e <= pos) return null
        val sb = StringBuilder(t)
        for (i in pos until e) sb[i] = if (t[i].isUpperCase()) t[i].lowercaseChar() else t[i].uppercaseChar()
        val nt = sb.toString()
        return ViEdit(nt, ViMotions.clamp(nt, e))
    }

    /** `p` ([after]) / `P`, [n] times, of [reg] (linewise or not). */
    fun paste(t: String, pos: Int, n: Int, after: Boolean, reg: ViRegister): ViEdit {
        if (reg.linewise) {
            val lines = List(n) { reg.text.removeSuffix("\n") }.joinToString("\n")
            return if (after) {
                val at = TextOps.lineEnd(t, pos)
                val nt = t.substring(0, at) + "\n" + lines + t.substring(at)
                ViEdit(nt, ViMotions.firstNonBlank(nt, at + 1))
            } else {
                val at = TextOps.lineStart(t, pos)
                val nt = t.substring(0, at) + lines + "\n" + t.substring(at)
                ViEdit(nt, ViMotions.firstNonBlank(nt, at))
            }
        }
        val body = reg.text.repeat(n)
        val at = if (after && pos < t.length && t[pos] != '\n') pos + 1 else pos
        val nt = t.substring(0, at) + body + t.substring(at)
        val cursor = if ('\n' in body) at else at + body.length - 1
        return ViEdit(nt, maxOf(cursor, 0))
    }

    /** Visual `>` / `<`: shift the lines from [r]`.start` to [r]`.end` by four spaces (a leading tab counts as one level when outdenting). */
    fun indent(t: String, r: ViRange, outdent: Boolean): ViEdit {
        val ls = TextOps.lineStart(t, r.start)
        val le = TextOps.lineEnd(t, r.end)
        val out = t.substring(ls, le).split("\n").joinToString("\n") { line ->
            when {
                !outdent -> if (line.isEmpty()) line else "    $line"
                line.startsWith("\t") -> line.substring(1)
                else -> line.substring(minOf(4, line.takeWhile { it == ' ' }.length))
            }
        }
        val nt = t.substring(0, ls) + out + t.substring(le)
        return ViEdit(nt, ViMotions.firstNonBlank(nt, ls))
    }

    /** Visual `~` (toggle), `u` (lower) and `U` (upper) over [r]. */
    fun caseChange(t: String, r: ViRange, mode: Char): ViEdit {
        val s = if (r.linewise) TextOps.lineStart(t, r.start) else r.start
        val e = if (r.linewise) TextOps.lineEnd(t, r.end) else r.end
        val body = t.substring(s, e).map {
            when (mode) {
                'u' -> it.lowercaseChar()
                'U' -> it.uppercaseChar()
                else -> if (it.isUpperCase()) it.lowercaseChar() else it.uppercaseChar()
            }
        }.joinToString("")
        val nt = t.substring(0, s) + body + t.substring(e)
        return ViEdit(nt, ViMotions.clamp(nt, s))
    }

    /** Visual `p`: replace [r] with [reg]; the replaced text becomes the register. */
    fun replaceSelection(t: String, r: ViRange, reg: ViRegister): ViEdit {
        if (r.linewise) {
            val ls = TextOps.lineStart(t, r.start)
            val le = TextOps.lineEnd(t, r.end)
            val nt = t.substring(0, ls) + reg.text.removeSuffix("\n") + t.substring(le)
            return ViEdit(nt, ViMotions.firstNonBlank(nt, ls), register = ViRegister(t.substring(ls, le) + "\n", true))
        }
        val repl = if (reg.linewise) "\n" + reg.text else reg.text
        val nt = t.substring(0, r.start) + repl + t.substring(r.end)
        val cursor = if ('\n' in repl) r.start + (if (reg.linewise) 1 else 0) else r.start + repl.length - 1
        val old = if (r.end > r.start) ViRegister(t.substring(r.start, r.end), false) else null
        return ViEdit(nt, ViMotions.clamp(nt, maxOf(cursor, r.start)), register = old)
    }
}
