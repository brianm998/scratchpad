package scratchpad.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.focusable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import scratchpad.desktop.ui.ItemList
import scratchpad.desktop.ui.ProjectPane
import scratchpad.desktop.ui.TopBar

private val isMac = System.getProperty("os.name").lowercase().contains("mac")

@Composable
fun App(state: AppState) {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            Column(
                Modifier.fillMaxSize().focusRequester(focus).focusable().onPreviewKeyEvent { e ->
                    val mod = if (isMac) e.isMetaPressed else e.isCtrlPressed
                    if (e.type == KeyEventType.KeyDown && mod && e.key == Key.N) {
                        state.newItemInFirstSelected()
                        true
                    } else {
                        false
                    }
                },
            ) {
                TopBar(state)
                HorizontalDivider()
                Row(Modifier.fillMaxSize()) {
                    ProjectPane(state, Modifier.width(260.dp).fillMaxHeight())
                    VerticalDivider()
                    MainPane(state, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun MainPane(state: AppState, modifier: Modifier) {
    val screen by state.screen.collectAsState()
    when (val sc = screen) {
        Screen.ProjectItems -> ItemList(state, modifier)
        is Screen.ItemEdit -> Column(modifier.padding(16.dp)) {
            TextButton(onClick = { state.showList() }, modifier = Modifier.testTag("back")) { Text("Back") }
            Text("Item ${sc.itemId}", modifier = Modifier.testTag("item-placeholder"))
        }
    }
}
