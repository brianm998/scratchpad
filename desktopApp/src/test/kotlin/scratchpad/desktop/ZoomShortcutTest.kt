package scratchpad.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.desktop.platform.FontZoom
import scratchpad.desktop.platform.fontZoomShortcut
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.shared.settings.EditingMode
import scratchpad.shared.settings.FontSize
import scratchpad.shared.settings.SettingsRepository
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ZoomShortcutTest {
    @Test
    fun mappingBothPlatforms() {
        for (mac in listOf(true, false)) {
            assertEquals(FontZoom.BIGGER, fontZoomShortcut(Key.Equals, true, true))
            assertEquals(FontZoom.BIGGER, fontZoomShortcut(Key.Plus, true, true))
            assertEquals(FontZoom.BIGGER, fontZoomShortcut(Key.NumPadAdd, true, true))
            assertEquals(FontZoom.SMALLER, fontZoomShortcut(Key.Minus, true, true))
            assertEquals(FontZoom.SMALLER, fontZoomShortcut(Key.NumPadSubtract, true, true))
            assertEquals(FontZoom.RESET, fontZoomShortcut(Key.Zero, true, true))
            assertEquals(null, fontZoomShortcut(Key.Minus, true, false), "no modifier mac=$mac")
            assertEquals(null, fontZoomShortcut(Key.Equals, true, false))
            assertEquals(null, fontZoomShortcut(Key.Minus, false, true), "key up")
            assertEquals(null, fontZoomShortcut(Key.A, true, true))
        }
    }

    @Test
    fun worksWhileBodyFocusedInEveryModeAndPlatform() {
        for (mode in EditingMode.entries) for (mac in listOf(true, false)) runComposeUiTest {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val dir = Files.createTempDirectory("scratchpad-test").toFile()
            val db = DatabaseFactory.open(dir)
            val settings = SettingsRepository(db)
            val projects = ProjectRepository(db)
            val items = ItemRepository(db)
            val state = AppState(
                projects, StatusRepository(db), items, FakeClipboard(), scope,
                settingsRepo = settings, dataDir = dir,
            )
            val project = projects.create("Alpha")
            val item = items.create(project.id, "Title", "hello world")
            state.setEditingMode(mode)
            setContent { App(state, mac) }
            state.clickProject(project.id, toggle = false, range = false)
            waitForIdle()
            state.openItem(item.id)
            waitForIdle()
            onNodeWithTag("edit-body").performClick()
            waitForIdle()

            fun press(key: Key) {
                onNodeWithTag("edit-body").performKeyInput {
                    withKeyDown(if (mac) Key.MetaLeft else Key.CtrlLeft) { pressKey(key) }
                }
                waitForIdle()
            }
            val msg = "$mode mac=$mac"
            press(Key.Equals)
            assertEquals(FontSize.DEFAULT + 1, state.fonts.size.value, "bigger $msg")
            press(Key.Minus)
            press(Key.Minus)
            assertEquals(FontSize.DEFAULT - 1, state.fonts.size.value, "smaller $msg")
            press(Key.Zero)
            assertEquals(FontSize.DEFAULT, state.fonts.size.value, "reset $msg")

            state.flushEdits()
            assertEquals("hello world", items.get(item.id)!!.body, "body unchanged $msg")
            scope.cancel()
        }
    }
}
