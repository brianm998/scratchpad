package scratchpad.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.desktop.platform.NavShortcut
import scratchpad.desktop.platform.navShortcut
import scratchpad.desktop.ui.edit.EditField
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.nav.NavStateRepository
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class NavigationUiTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir: File = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val statuses = StatusRepository(db)
        fun newState() = AppState(projects, statuses, items, FakeClipboard(), scope, navRepo = NavStateRepository(db))
        val state = newState()
    }

    private fun eventually(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 5000
        while (!check() && System.currentTimeMillis() < end) Thread.sleep(25)
        assertTrue(check(), "condition not reached")
    }

    @Test
    fun backAndForwardRestoreListAndCursor() = runComposeUiTest {
        val f = Fixture()
        val a = f.projects.create("Alpha")
        val item = f.items.create(a.id, "t")
        f.items.update(item.id, "title", "body text", a.id, item.statusId, item.priority)
        setContent { App(f.state) }
        f.state.clickProject(a.id, toggle = false, range = false)
        waitForIdle()
        f.state.openItem(item.id)
        waitForIdle()
        f.state.editSource!!.restoreSelection(EditField.BODY, 3, 3)
        waitForIdle()

        f.state.goBack()
        waitForIdle()
        assertEquals(Screen.ProjectItems, f.state.screen.value)
        assertEquals(setOf(a.id), f.state.selection.value.ids)
        assertTrue(f.state.canGoForward.value)

        f.state.goForward()
        waitForIdle()
        assertEquals(Screen.ItemEdit(item.id), f.state.screen.value)
        val edit = f.state.editSource
        assertNotNull(edit)
        assertEquals(EditField.BODY, edit.focusedField)
        assertEquals(TextRange(3), edit.focusedSelection)
        f.scope.cancel()
    }

    @Test
    fun navigatingAfterBackDropsForward() = runComposeUiTest {
        val f = Fixture()
        val a = f.projects.create("Alpha")
        val b = f.projects.create("Beta")
        setContent { App(f.state) }
        f.state.clickProject(a.id, false, false)
        f.state.clickProject(b.id, false, false)
        f.state.goBack()
        assertEquals(setOf(a.id), f.state.selection.value.ids)
        assertTrue(f.state.canGoForward.value)
        f.state.toggleStatus(f.state.statuses.value.first().id)
        assertFalse(f.state.canGoForward.value)
        f.scope.cancel()
    }

    @Test
    fun recreatingStateRestoresCurrentScreen() = runComposeUiTest {
        val f = Fixture()
        val a = f.projects.create("Alpha")
        val item = f.items.create(a.id, "t")
        f.state.clickProject(a.id, false, false)
        f.state.openItem(item.id)
        f.state.flushEdits()
        val again = f.newState()
        assertEquals(Screen.ItemEdit(item.id), again.screen.value)
        assertEquals(setOf(a.id), again.selection.value.ids)
        assertTrue(again.canGoBack.value)
        f.scope.cancel()
    }

    @Test
    fun deletedItemEntriesAreSkipped() = runComposeUiTest {
        val f = Fixture()
        val a = f.projects.create("Alpha")
        val item = f.items.create(a.id, "t")
        f.state.clickProject(a.id, false, false)
        f.state.openItem(item.id)
        f.state.showList()
        f.items.delete(item.id)
        f.state.goBack()
        // The edit entry is gone, so back lands on the list entry before it.
        assertEquals(Screen.ProjectItems, f.state.screen.value)
        assertFalse(f.state.canGoBack.value && f.state.screen.value is Screen.ItemEdit)
        f.scope.cancel()
    }

    @Test
    fun shortcutMapping() {
        fun ev(k: Key, alt: Boolean = false, meta: Boolean = false): KeyEvent {
            val mods = (if (alt) java.awt.event.InputEvent.ALT_DOWN_MASK else 0) or
                (if (meta) java.awt.event.InputEvent.META_DOWN_MASK else 0)
            val awt = java.awt.event.KeyEvent(
                object : java.awt.Component() {}, java.awt.event.KeyEvent.KEY_PRESSED, 0L, mods,
                k.nativeKeyCode, java.awt.event.KeyEvent.CHAR_UNDEFINED,
            )
            return KeyEvent(awt)
        }
        assertEquals(NavShortcut.BACK, navShortcut(ev(Key.DirectionLeft, alt = true), mac = false))
        assertEquals(NavShortcut.FORWARD, navShortcut(ev(Key.DirectionRight, alt = true), mac = false))
        assertEquals(NavShortcut.BACK, navShortcut(ev(Key.LeftBracket, meta = true), mac = true))
        assertEquals(NavShortcut.FORWARD, navShortcut(ev(Key.RightBracket, meta = true), mac = true))
        assertEquals(null, navShortcut(ev(Key.DirectionLeft), mac = false))
    }
}
