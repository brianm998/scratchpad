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
import scratchpad.shared.keys.SearchView

/** Test tag of the prompt line: `isearch-prompt-title` or `isearch-prompt-body`. */
fun searchPromptTag(field: FieldKind) = "isearch-prompt-${field.name.lowercase()}"

/** The `I-search: foo` line of an emacs incremental search; the part that did not match is red. */
@Composable
fun SearchPrompt(search: SearchView, field: FieldKind) {
    Text(
        buildAnnotatedString {
            append(search.prompt)
            append(search.matched)
            withStyle(SpanStyle(background = SEARCH_FAIL_COLOR, color = Color(0xFFB00020))) { append(search.failingPart) }
        },
        fontSize = 12.sp,
        maxLines = 1,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 2.dp).testTag(searchPromptTag(field)),
    )
}
