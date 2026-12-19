package scratchpad.shared.keys.vi

import scratchpad.shared.keys.TextOps

/** Pure vi motions. Positions are offsets of the character the Normal-mode block sits on. */
object ViMotions {
    /** Last valid Normal-mode cursor position of the line holding [pos] at or before [pos]. */
    fun clamp(text: String, pos: Int): Int {
        val p = pos.coerceIn(0, text.length)
        val s = TextOps.lineStart(text, p)
        val e = TextOps.lineEnd(text, p)
        return if (e == s) s else minOf(p, e - 1)
    }

    fun firstNonBlank(text: String, pos: Int): Int {
        val s = TextOps.lineStart(text, pos)
        val e = TextOps.lineEnd(text, pos)
        var i = s
        while (i < e && (text[i] == ' ' || text[i] == '\t')) i++
        return if (i >= e) clamp(text, e) else i
    }

    fun left(text: String, pos: Int, n: Int) = maxOf(pos - n, TextOps.lineStart(text, pos))

    fun right(text: String, pos: Int, n: Int) = clamp(text, minOf(pos + n, TextOps.lineEnd(text, pos)))

    private fun iterate(n: Int, start: Int, step: (Int) -> Int): Int {
        var p = start
        repeat(n) {
            val q = step(p)
            if (q == p) return p
            p = q
        }
        return p
    }

    fun wordForward(text: String, pos: Int, n: Int, big: Boolean) =
        clamp(text, iterate(n, pos) { TextOps.nextWordStart(text, it, big) })

    fun wordBack(text: String, pos: Int, n: Int, big: Boolean) =
        iterate(n, pos) { TextOps.prevWordStart(text, it, big) }

    fun wordEnd(text: String, pos: Int, n: Int, big: Boolean) =
        clamp(text, iterate(n, pos) { TextOps.wordEnd(text, it, big) })

    fun lineEndMotion(text: String, pos: Int, n: Int): Int {
        var p = pos
        repeat(n - 1) { p = TextOps.lineDown(text, p, 0) }
        return clamp(text, TextOps.lineEnd(text, p))
    }

    /** `j`/`k` by [n] lines (negative up) keeping [column]; stops at the first or last line. */
    fun vertical(text: String, pos: Int, n: Int, column: Int): Int {
        var p = pos
        repeat(kotlin.math.abs(n)) {
            val q = if (n > 0) TextOps.lineDown(text, p, column) else TextOps.lineUp(text, p, column)
            if (q == p) return clamp(text, p)
            p = q
        }
        return clamp(text, p)
    }

    fun lineCount(text: String) = text.count { it == '\n' } + 1

    /** Start offset of the zero-based [line], clamped to the last line. */
    fun lineOffset(text: String, line: Int): Int {
        var p = 0
        repeat(line.coerceIn(0, lineCount(text) - 1)) { p = text.indexOf('\n', p) + 1 }
        return p
    }

    /** `f F t T` with [n]th match; null when not found. [repeated] skips an adjacent match for `t`/`T`. */
    fun find(text: String, pos: Int, kind: Char, target: Char, n: Int, repeated: Boolean = false): Int? {
        val s = TextOps.lineStart(text, pos)
        val e = TextOps.lineEnd(text, pos)
        var found = 0
        when (kind) {
            'f', 't' -> {
                var i = pos + 1 + (if (kind == 't' && repeated) 1 else 0)
                while (i < e) {
                    if (text[i] == target && ++found == n) return if (kind == 't') i - 1 else i
                    i++
                }
            }
            else -> {
                var i = pos - 1 - (if (kind == 'T' && repeated) 1 else 0)
                while (i >= s) {
                    if (text[i] == target && ++found == n) return if (kind == 'T') i + 1 else i
                    i--
                }
            }
        }
        return null
    }

    fun reverse(kind: Char) = when (kind) {
        'f' -> 'F'
        'F' -> 'f'
        't' -> 'T'
        else -> 't'
    }
}
