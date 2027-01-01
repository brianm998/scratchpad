package scratchpad.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.test.withKeysDown
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.performTextInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.shared.copy.CopyFormatter
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.nav.NavStateRepository
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.shared.settings.EditingMode
import scratchpad.shared.settings.SettingsRepository
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class EditingModesUiTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val clipboard = FakeClipboard()
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val settings = SettingsRepository(db)
        val state = AppState(
            projects, StatusRepository(db), items, clipboard, scope,
            navRepo = NavStateRepository(db), settingsRepo = settings, dataDir = dir,
        )
        val project = projects.create("Alpha")
        val item = items.create(project.id, "Title", "hello world")
    }

    private fun ComposeUiTest.open(f: Fixture, mode: EditingMode, mac: Boolean) {
        f.state.setEditingMode(mode)
        setContent { App(f.state, mac) }
        f.state.clickProject(f.project.id, toggle = false, range = false)
        waitForIdle()
        f.state.openItem(f.item.id)
        waitForIdle()
        onNodeWithTag("edit-body").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.chord(mac: Boolean, mac1: Key, other: Key, shift: Boolean = false) {
        onNodeWithTag("edit-body").performKeyInput {
            val mod = if (mac) Key.MetaLeft else Key.CtrlLeft
            val keys = if (shift) listOf(mod, Key.ShiftLeft) else listOf(mod)
            withKeysDown(keys) { pressKey(if (mac) mac1 else other) }
        }
        waitForIdle()
    }

    /**
     * The FIND chord only bumps [scratchpad.desktop.AppState.searchFocusRequest]; SearchBox focuses
     * the field from a LaunchedEffect, so focus lands a frame or two after the key event and one
     * `waitForIdle()` can read the semantics mid-focus-change, where Compose throws its own internal
     * error. Wait for the chord to have reached the app shortcut, then for the focus, and finish
     * with the plain assertion so a search box that never takes focus still fails loudly.
     */
    private fun ComposeUiTest.awaitSearchFocus(f: Fixture, mode: EditingMode, mac: Boolean) {
        val where = "$mode mac=$mac"
        waitUntil(conditionDescription = "$where FIND chord", timeoutMillis = 10_000) {
            f.state.searchFocusRequest.value > 0
        }
        waitUntil(conditionDescription = "$where search field focus", timeoutMillis = 10_000) {
            runCatching { onNodeWithTag("search-field").assertIsFocused() }.isSuccess
        }
        onNodeWithTag("search-field").assertIsFocused()
    }

    private fun assertNewItemOpened(f: Fixture, msg: String) {
        val sc = f.state.screen.value
        assert(sc is Screen.ItemEdit && sc.itemId != f.item.id) { "$msg: screen is $sc" }
    }

    private fun forEachCase(block: ComposeUiTest.(EditingMode, Boolean) -> Unit) {
        for (mode in EditingMode.entries) for (mac in listOf(true, false)) {
            runComposeUiTest { block(mode, mac) }
        }
    }

    @Test
    fun backAndForwardShortcuts() = forEachCase { mode, mac ->
        val f = Fixture()
        open(f, mode, mac)
        onNodeWithTag("edit-body").performKeyInput {
            if (mac) withKeyDown(Key.MetaLeft) { pressKey(Key.LeftBracket) }
            else withKeyDown(Key.AltLeft) { pressKey(Key.DirectionLeft) }
        }
        waitForIdle()
        assertEquals(Screen.ProjectItems, f.state.screen.value, "$mode mac=$mac back")
        onRoot().performKeyInput {
            if (mac) withKeyDown(Key.MetaLeft) { pressKey(Key.RightBracket) }
            else withKeyDown(Key.AltLeft) { pressKey(Key.DirectionRight) }
        }
        waitForIdle()
        assertEquals(Screen.ItemEdit(f.item.id), f.state.screen.value, "$mode mac=$mac forward")
        f.scope.cancel()
    }

    @Test
    fun copyShortcutAndButton() = forEachCase { mode, mac ->
        val f = Fixture()
        open(f, mode, mac)
        val expected = CopyFormatter.format(
            "Title", "hello world", emptyList(), scratchpad.shared.settings.SettingsRepository.DEFAULT_TRAILING_COMMENT,
        )
        chord(mac, Key.C, Key.C, shift = true)
        assertEquals(expected, f.clipboard.copied, "$mode mac=$mac shortcut")
        assertEquals("hello world", f.state.editSource!!.body.text)
        f.clipboard.copied = null
        onNodeWithTag("edit-copy").performClick()
        waitForIdle()
        assertEquals(expected, f.clipboard.copied, "$mode mac=$mac button")
        f.scope.cancel()
    }

    @Test
    fun findShortcutFocusesSearch() = forEachCase { mode, mac ->
        val f = Fixture()
        open(f, mode, mac)
        // Windows/Linux: Ctrl-F is the mode's in emacs/vi, so use Ctrl-Shift-F there.
        chord(mac, Key.F, Key.F, shift = !mac && mode != EditingMode.NATIVE)
        awaitSearchFocus(f, mode, mac)
        assertEquals("hello world", f.state.editSource!!.body.text)
        f.scope.cancel()
    }

    @Test
    fun ctrlShiftFindAndNewWorkInEveryMode() = forEachCase { mode, mac ->
        val f = Fixture()
        open(f, mode, mac)
        chord(mac, Key.F, Key.F, shift = !mac)
        awaitSearchFocus(f, mode, mac)
        if (!mac) {
            onNodeWithTag("edit-body").performClick()
            chord(mac, Key.N, Key.N, shift = true)
            assertNewItemOpened(f, "$mode new item")
        }
        f.scope.cancel()
    }

    @Test
    fun emacsCtrlNAndCtrlFReachTheModeOnWindowsLinux() = runComposeUiTest {
        val f = Fixture()
        f.items.update(f.item.id, "Title", "ab\ncd", f.project.id, f.item.statusId, f.item.priority)
        open(f, EditingMode.EMACS, mac = false)
        chord(false, Key.P, Key.P) // clicking below the text puts the caret at the end
        chord(false, Key.A, Key.A) // C-a: start of line
        chord(false, Key.F, Key.F)
        assertEquals(1, f.state.editSource!!.body.selection.start)
        chord(false, Key.N, Key.N)
        assertEquals(4, f.state.editSource!!.body.selection.start)
        assertEquals(Screen.ItemEdit(f.item.id), f.state.screen.value)
        f.scope.cancel()
    }

    @Test
    fun nativeCtrlNAndCtrlFStayAppShortcuts() = runComposeUiTest {
        val f = Fixture()
        open(f, EditingMode.NATIVE, mac = false)
        chord(false, Key.N, Key.N)
        assertNewItemOpened(f, "native Ctrl-N")
        f.scope.cancel()
    }

    @Test
    fun switchingModeAppliesImmediately() = runComposeUiTest {
        val f = Fixture()
        open(f, EditingMode.NATIVE, mac = false)
        onNodeWithTag("edit-body").performTextInput("!")
        f.state.setEditingMode(EditingMode.EMACS)
        waitForIdle()
        onNodeWithTag("edit-body").performClick()
        onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.E) } }
        onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.A) } }
        waitForIdle()
        assertEquals(0, f.state.editSource!!.body.selection.start)

        f.state.setEditingMode(EditingMode.VI)
        waitForIdle()
        val before = f.state.editSource!!.body.text
        onNodeWithTag("edit-body").performClick()
        onNodeWithTag("edit-body").performKeyInput { pressKey(Key.Escape); pressKey(Key.Zero); pressKey(Key.X) }
        waitForIdle()
        assertEquals(before.drop(1), f.state.editSource!!.body.text)
        f.scope.cancel()
    }
}
