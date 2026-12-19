package scratchpad.desktop.ui.edit

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.ModeState
import scratchpad.shared.keys.vi.ViState

/** `-- NORMAL --` / `-- INSERT --` under the focused field in vi mode; nothing for other modes. */
@Composable
fun ModeIndicator(state: ModeState, field: FieldKind) {
    val vi = state as? ViState ?: return
    Text(
        vi.mode.label,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 2.dp).testTag("mode-indicator-${field.name.lowercase()}"),
    )
}
