package scratchpad.desktop.ui.search

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

private val highlightStyle = SpanStyle(background = Color(0xFFFFEB3B), fontWeight = FontWeight.Bold)

/** [text] with the given ranges (end exclusive) highlighted. */
fun highlighted(text: String, ranges: List<IntRange>): AnnotatedString = buildAnnotatedString {
    var pos = 0
    for (r in ranges.sortedBy { it.first }) {
        val start = r.first.coerceIn(pos, text.length)
        val end = (r.last + 1).coerceIn(start, text.length)
        if (start > pos) append(text.substring(pos, start))
        if (end > start) withStyle(highlightStyle) { append(text.substring(start, end)) }
        pos = end
    }
    if (pos < text.length) append(text.substring(pos))
}

/** Ranges in [text] where a query word (as a case-insensitive prefix of a word) occurs. */
fun wordRanges(text: String, query: String): List<IntRange> {
    val words = query.split(Regex("\\s+")).filter { w -> w.any { it.isLetterOrDigit() } }.map { it.lowercase() }
    if (words.isEmpty()) return emptyList()
    val lower = text.lowercase()
    val ranges = mutableListOf<IntRange>()
    for (w in words) {
        var i = lower.indexOf(w)
        while (i >= 0) {
            if (i == 0 || !lower[i - 1].isLetterOrDigit()) {
                var end = i + w.length
                while (end < text.length && lower[end].isLetterOrDigit()) end++
                ranges += i until end
            }
            i = lower.indexOf(w, i + 1)
        }
    }
    return ranges.sortedBy { it.first }.fold(mutableListOf()) { acc, r ->
        if (acc.isNotEmpty() && r.first <= acc.last().last + 1) {
            acc[acc.size - 1] = acc.last().first..maxOf(acc.last().last, r.last)
        } else {
            acc += r
        }
        acc
    }
}
