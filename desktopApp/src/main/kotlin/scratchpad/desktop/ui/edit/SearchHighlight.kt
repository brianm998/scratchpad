package scratchpad.desktop.ui.edit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** A painted span of the text; [color] null keeps the text colour. */
data class HighlightSpan(val start: Int, val end: Int, val background: Color, val color: Color? = null)

/** macOS-style selection blue, used for the emacs region. */
val REGION_COLOR = Color(0xFFB3D4FC)

/** Emacs's magenta3, the current incremental-search match. */
val MATCH_COLOR = Color(0xFFCD00CD)

/** Draws [spans] (later ones on top) while the real selection stays collapsed. */
fun spanHighlight(spans: List<HighlightSpan>): VisualTransformation =
    if (spans.isEmpty()) VisualTransformation.None
    else VisualTransformation { text ->
        val b = AnnotatedString.Builder(text)
        for (sp in spans) {
            val a = minOf(sp.start, sp.end).coerceIn(0, text.length)
            val e = maxOf(sp.start, sp.end).coerceIn(0, text.length)
            if (a < e) b.addStyle(SpanStyle(background = sp.background, color = sp.color ?: Color.Unspecified), a, e)
        }
        TransformedText(b.toAnnotatedString(), OffsetMapping.Identity)
    }

/** The emacs region between [mark] and [cursor], with the current search match [match] on top of it. */
fun regionHighlight(mark: Int?, cursor: Int, match: IntRange? = null, color: Color = REGION_COLOR): VisualTransformation =
    spanHighlight(
        buildList {
            if (mark != null && mark != cursor) add(HighlightSpan(minOf(mark, cursor), maxOf(mark, cursor), color))
            if (match != null) add(HighlightSpan(match.first, match.last + 1, MATCH_COLOR, Color.White))
        },
    )
