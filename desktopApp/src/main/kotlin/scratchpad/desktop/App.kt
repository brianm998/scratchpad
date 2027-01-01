package scratchpad.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.focusable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import scratchpad.desktop.platform.NavShortcut
import scratchpad.desktop.platform.isMac
import scratchpad.desktop.platform.navShortcut
import androidx.compose.runtime.key
import scratchpad.desktop.ui.ItemList
import scratchpad.desktop.ui.edit.EditItemScreen
import scratchpad.desktop.ui.ProjectPane
import scratchpad.desktop.ui.TopBar
import scratchpad.desktop.ui.search.SearchResults
import scratchpad.desktop.ui.settings.SettingsScreen


// Neutral grays in place of Material's purple-tinted off-white surfaces.
internal val scratchPadColors = lightColorScheme(
    background = Color(0xFFE4E4E4),
    surface = Color(0xFFE4E4E4),
    surfaceVariant = Color(0xFFD6D6D6),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F6F6),
    surfaceContainer = Color(0xFFF2F2F2), // dropdown menus
    surfaceContainerHigh = Color(0xFFEEEEEE), // dialogs
    surfaceContainerHighest = Color(0xFFE8E8E8),
    surfaceBright = Color(0xFFFAFAFA),
    surfaceDim = Color(0xFFDEDEDE),
)

@Composable
fun App(state: AppState, mac: Boolean = isMac) {
    val textFocus = remember { scratchpad.desktop.platform.TextFieldFocus() }
    val editingMode by state.editingMode.collectAsState()
    textFocus.modeOwnsCtrl = editingMode != scratchpad.shared.settings.EditingMode.NATIVE
    androidx.compose.runtime.CompositionLocalProvider(
        scratchpad.desktop.platform.LocalMac provides mac,
        scratchpad.desktop.platform.LocalTextFieldFocus provides textFocus,
    ) {
    MaterialTheme(colorScheme = scratchPadColors) {
    scratchpad.desktop.ui.FontTheme(state.fonts) {
        Surface(Modifier.fillMaxSize()) {
            val focus = remember { FocusRequester() }
            var hasFocus by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            val screen by state.screen.collectAsState()
            // A copy that left images out of the clipboard says so, once, wherever Copy was pressed.
            val snackbarHost = remember { SnackbarHostState() }
            val copyNotice by state.copyNotice.message.collectAsState()
            LaunchedEffect(copyNotice) {
                val notice = copyNotice ?: return@LaunchedEffect
                snackbarHost.showSnackbar(notice)
                state.copyNotice.consume()
            }
            // When a screen change leaves nothing focused (the edit field went away), take focus
            // back so window-level shortcuts keep working without a click.
            LaunchedEffect(screen) {
                kotlinx.coroutines.yield()
                if (!hasFocus) focus.requestFocus()
            }
            Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().focusRequester(focus)
                    .onFocusChanged { hasFocus = it.hasFocus }.focusable().onPreviewKeyEvent { e ->
                    when (navShortcut(e, mac)) {
                        NavShortcut.BACK -> { state.goBack(); return@onPreviewKeyEvent true }
                        NavShortcut.FORWARD -> { state.goForward(); return@onPreviewKeyEvent true }
                        null -> {}
                    }
                    when (scratchpad.desktop.platform.fontZoomShortcut(e, mac)) {
                        scratchpad.desktop.platform.FontZoom.BIGGER -> { state.fonts.bigger(); return@onPreviewKeyEvent true }
                        scratchpad.desktop.platform.FontZoom.SMALLER -> { state.fonts.smaller(); return@onPreviewKeyEvent true }
                        scratchpad.desktop.platform.FontZoom.RESET -> { state.fonts.reset(); return@onPreviewKeyEvent true }
                        null -> {}
                    }
                    when (scratchpad.desktop.platform.appChord(e, mac, textFocus.claimsCtrlNF)) {
                        scratchpad.desktop.platform.AppChord.FIND -> { state.requestSearchFocus(); true }
                        scratchpad.desktop.platform.AppChord.NEW_ITEM -> { state.newItemInFirstSelected(); true }
                        null -> false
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
            SnackbarHost(snackbarHost, Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 24.dp))
            }
        }
    }
    }
    }
}

@Composable
private fun MainPane(state: AppState, modifier: Modifier) {
    val screen by state.screen.collectAsState()
    val token by state.restoreToken.collectAsState()
    key(token) {
        when (val sc = screen) {
            Screen.ProjectItems -> ItemList(state, modifier)
            Screen.Search -> SearchResults(state, modifier)
            is Screen.ItemEdit -> key(sc.itemId) { EditItemScreen(state, sc.itemId, modifier) }
            Screen.Settings -> SettingsScreen(state, modifier)
        }
    }
}
