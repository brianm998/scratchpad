package scratchpad.desktop.ui.edit

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.ModeState
import scratchpad.shared.keys.vi.ViState

/** Emacs's RosyBrown1: the part of an incremental-search string that does not match. */
val SEARCH_FAIL_COLOR = Color(0xFFFFC1C1)

/**
 * `-- NORMAL --` / `-- INSERT --` under the focused field in vi mode, the `I-search: ` line
 * during an emacs search over [text]; nothing otherwise.
 */
@Composable
fun ModeIndicator(state: ModeState, field: FieldKind, text: String = "") {
    val name = field.name.lowercase()
    val search = state.searchView(text)
    if (search != null) {
        Text(
            buildAnnotatedString {
                append(search.prompt)
                append(search.matched)
                withStyle(SpanStyle(background = SEARCH_FAIL_COLOR, color = Color.Black)) { append(search.failingPart) }
            },
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 2.dp).testTag("isearch-$name"),
        )
        return
    }
    val vi = state as? ViState ?: return
    Text(
        vi.mode.label,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 2.dp).testTag("mode-indicator-$name"),
    )
}
