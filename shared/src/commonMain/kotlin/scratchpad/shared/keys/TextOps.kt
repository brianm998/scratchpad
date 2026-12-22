package scratchpad.shared.keys

/** Pure text navigation helpers shared by the emacs and vi handlers. Positions are cursor offsets. */
object TextOps {
    /** Offset of the first character of the line containing [pos]. */
    fun lineStart(text: String, pos: Int): Int {
        val i = text.lastIndexOf('\n', pos - 1)
        return if (pos == 0) 0 else i + 1
    }

    /** Offset of the newline ending the line containing [pos] (or the text length). */
    fun lineEnd(text: String, pos: Int): Int {
        val i = text.indexOf('\n', pos)
        return if (i < 0) text.length else i
    }

    /** Offset of the first character of [pos]'s line that is not a space or tab (the line end if blank). */
    fun lineIndentEnd(text: String, pos: Int): Int {
        val end = lineEnd(text, pos)
        var i = lineStart(text, pos)
        while (i < end && (text[i] == ' ' || text[i] == '\t')) i++
        return i
    }

    /** Moves to the previous line keeping the column; [pos] unchanged on the first line. */
    fun lineUp(text: String, pos: Int, column: Int = pos - lineStart(text, pos)): Int {
        val start = lineStart(text, pos)
        if (start == 0) return pos
        val prevEnd = start - 1
        val prevStart = lineStart(text, prevEnd)
        return prevStart + column.coerceAtMost(prevEnd - prevStart)
    }

    /** Moves to the next line keeping the column; [pos] unchanged on the last line. */
    fun lineDown(text: String, pos: Int, column: Int = pos - lineStart(text, pos)): Int {
        val end = lineEnd(text, pos)
        if (end >= text.length) return pos
        val nextStart = end + 1
        val nextEnd = lineEnd(text, nextStart)
        return nextStart + column.coerceAtMost(nextEnd - nextStart)
    }

    private enum class Cls { SPACE, WORD, PUNCT }

    private fun cls(c: Char, big: Boolean): Cls = when {
        c.isWhitespace() -> Cls.SPACE
        big -> Cls.WORD
        c.isLetterOrDigit() || c == '_' -> Cls.WORD
        else -> Cls.PUNCT
    }

    /** Vi `w` (or `W` when [big]): start of the next word; the text length at the end. */
    fun nextWordStart(text: String, pos: Int, big: Boolean = false): Int {
        var i = pos
        val n = text.length
        if (i >= n) return n
        val c = cls(text[i], big)
        if (c != Cls.SPACE) while (i < n && cls(text[i], big) == c) i++
        while (i < n && cls(text[i], big) == Cls.SPACE) i++
        return i
    }

    /** Vi `b` / `B`: start of the current word, or of the previous one when already at a start. */
    fun prevWordStart(text: String, pos: Int, big: Boolean = false): Int {
        var i = pos
        while (i > 0 && cls(text[i - 1], big) == Cls.SPACE) i--
        if (i == 0) return 0
        val c = cls(text[i - 1], big)
        while (i > 0 && cls(text[i - 1], big) == c) i--
        return i
    }

    /** Vi `e` / `E`: offset of the last character of the current or next word (the text end if none). */
    fun wordEnd(text: String, pos: Int, big: Boolean = false): Int {
        val n = text.length
        var i = pos + 1
        while (i < n && cls(text[i], big) == Cls.SPACE) i++
        if (i >= n) return maxOf(n - 1, pos).coerceIn(0, n)
        val c = cls(text[i], big)
        while (i + 1 < n && cls(text[i + 1], big) == c) i++
        return i
    }

    /** Start of the paragraph containing [pos], or of the previous one when [pos] is on a blank line or at a start. */
    fun paragraphStart(text: String, pos: Int): Int {
        var i = pos
        while (i > 0 && text[i - 1] == '\n') i--
        val j = text.lastIndexOf("\n\n", (i - 1).coerceAtLeast(0))
        return if (i == 0 || j < 0) 0 else j + 2
    }

    /** End of the paragraph containing [pos] (the blank line after it), or of the next one when already there. */
    fun paragraphEnd(text: String, pos: Int): Int {
        var i = pos
        while (i < text.length && text[i] == '\n') i++
        val j = text.indexOf("\n\n", i)
        return if (j < 0) text.length else j
    }

    /** Offsets just after each sentence's final punctuation (or last text before a blank line), ascending. */
    private fun sentenceEnds(text: String): List<Int> {
        val n = text.length
        val ends = sortedSetOf<Int>()
        var i = 0
        while (i < n) {
            val c = text[i]
            if (c == '.' || c == '?' || c == '!') {
                var j = i + 1
                while (j < n && text[j] in "\"')]") j++
                if (j == n || text[j].isWhitespace()) {
                    ends.add(j)
                    i = j
                    continue
                }
            } else if (c == '\n' && i + 1 < n && text[i + 1] == '\n') {
                var k = i
                while (k > 0 && text[k - 1].isWhitespace()) k--
                if (k > 0) ends.add(k)
            }
            i++
        }
        return ends.toList()
    }

    private fun sentenceStarts(text: String): List<Int> {
        val n = text.length
        fun skip(from: Int): Int {
            var m = from
            while (m < n && text[m].isWhitespace()) m++
            return m
        }
        val starts = sortedSetOf<Int>()
        val first = skip(0)
        if (first < n) starts.add(first)
        for (e in sentenceEnds(text)) {
            val m = skip(e)
            if (m < n) starts.add(m)
        }
        return starts.toList()
    }

    /** Emacs `M-a`: start of the sentence containing [pos], or of the previous one when already at a start. */
    fun sentenceStart(text: String, pos: Int): Int =
        sentenceStarts(text).lastOrNull { it < pos } ?: 0

    /** Emacs `M-e`: just after the end of the current sentence, or of the next one when already there. */
    fun sentenceEnd(text: String, pos: Int): Int =
        sentenceEnds(text).firstOrNull { it > pos } ?: text.length

    private fun isEmacsWord(c: Char) = c.isLetterOrDigit()

    private fun isApostrophe(c: Char) = c == '\'' || c == '’'

    /** True when the char at [i] is a word char, or an apostrophe between two word chars. */
    private fun isEmacsWordAt(text: String, i: Int): Boolean {
        val c = text[i]
        if (isEmacsWord(c)) return true
        return isApostrophe(c) && i > 0 && i + 1 < text.length &&
            isEmacsWord(text[i - 1]) && isEmacsWord(text[i + 1])
    }

    /** Emacs word end: `M-d`, `C-Right`, ... (`M-f` itself uses [spaceWordForward]). */
    fun emacsWordForward(text: String, pos: Int): Int {
        var i = pos
        val n = text.length
        while (i < n && !isEmacsWordAt(text, i)) i++
        while (i < n && isEmacsWordAt(text, i)) i++
        return i
    }

    /** Emacs word start: `M-Backspace`, `C-Left`, ... (`M-b` itself uses [spaceWordBackward]). */
    fun emacsWordBackward(text: String, pos: Int): Int {
        var i = pos
        while (i > 0 && !isEmacsWordAt(text, i - 1)) i--
        while (i > 0 && isEmacsWordAt(text, i - 1)) i--
        return i
    }

    /** Emacs-mode `M-f`: end of the next run of non-white-space. */
    fun spaceWordForward(text: String, pos: Int): Int {
        var i = pos
        while (i < text.length && text[i].isWhitespace()) i++
        while (i < text.length && !text[i].isWhitespace()) i++
        return i
    }

    /** Emacs-mode `M-b`: start of the previous run of non-white-space. */
    fun spaceWordBackward(text: String, pos: Int): Int {
        var i = pos
        while (i > 0 && text[i - 1].isWhitespace()) i--
        while (i > 0 && !text[i - 1].isWhitespace()) i--
        return i
    }

    private fun closerFor(c: Char): Char? = when (c) { '(' -> ')'; '[' -> ']'; '{' -> '}'; '"' -> '"'; else -> null }
    private fun openerFor(c: Char): Char? = when (c) { ')' -> '('; ']' -> '['; '}' -> '{'; '"' -> '"'; else -> null }

    /** Emacs `C-M-f`: over the next balanced expression (bracket, quote, word or single character). */
    fun sexpForward(text: String, pos: Int): Int {
        val n = text.length
        var i = pos
        while (i < n && text[i].isWhitespace()) i++
        if (i >= n) return n
        val c = text[i]
        val close = closerFor(c)
        if (close != null) {
            if (c == '"') {
                val j = text.indexOf('"', i + 1)
                return if (j < 0) n else j + 1
            }
            var depth = 0
            var j = i
            while (j < n) {
                if (text[j] == c) depth++ else if (text[j] == close) depth--
                j++
                if (depth == 0) return j
            }
            return n
        }
        if (isEmacsWordAt(text, i)) return emacsWordForward(text, i)
        return i + 1
    }

    /** Emacs `C-M-b`: over the previous balanced expression. */
    fun sexpBackward(text: String, pos: Int): Int {
        var i = pos.coerceIn(0, text.length)
        while (i > 0 && text[i - 1].isWhitespace()) i--
        if (i <= 0) return 0
        val c = text[i - 1]
        val open = openerFor(c)
        if (open != null) {
            if (c == '"') {
                val j = text.lastIndexOf('"', i - 2)
                return if (j < 0) 0 else j
            }
            var depth = 0
            var j = i
            while (j > 0) {
                j--
                if (text[j] == c) depth++ else if (text[j] == open) depth--
                if (depth == 0) return j
            }
            return 0
        }
        if (isEmacsWordAt(text, i - 1)) return emacsWordBackward(text, i)
        return i - 1
    }
}
