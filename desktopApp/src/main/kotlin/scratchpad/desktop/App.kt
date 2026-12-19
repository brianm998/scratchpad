package scratchpad.desktop

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

const val PLACEHOLDER_TEXT = "ScratchPad"

@Composable
fun App() {
    MaterialTheme {
        Text(PLACEHOLDER_TEXT)
    }
}
