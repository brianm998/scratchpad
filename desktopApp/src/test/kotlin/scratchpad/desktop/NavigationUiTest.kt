package scratchpad.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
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
    fun doubleClickingProjectShowsItsItemList() = runComposeUiTest {
        val f = Fixture()
        val a = f.projects.create("Alpha")
        val item = f.items.create(a.id, "t")
        setContent { App(f.state) }
        f.state.openItem(item.id)
        waitForIdle()
        assertEquals(Screen.ItemEdit(item.id), f.state.screen.value)

        onNodeWithTag("project-${a.id}").performMouseInput { doubleClick() }
        waitForIdle()
        assertEquals(Screen.ProjectItems, f.state.screen.value)
        assertEquals(setOf(a.id), f.state.selection.value.ids)
        f.scope.cancel()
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
    fun backAndForwardSkipItemDeletedThroughConfirmation() = runComposeUiTest {
        val f = Fixture()
        val a = f.projects.create("Alpha")
        val item = f.items.create(a.id, "t")
        setContent { App(f.state) }
        f.state.clickProject(a.id, false, false)
        waitForIdle()
        f.state.openItem(item.id)
        waitForIdle()
        f.state.showList()
        waitForIdle()

        f.state.itemDeletion.request(item.id)
        f.state.itemDeletion.confirm()
        eventually { f.items.get(item.id) == null }
        waitForIdle()

        f.state.goBack()
        waitForIdle()
        assertEquals(Screen.ProjectItems, f.state.screen.value)
        f.state.goForward()
        waitForIdle()
        assertEquals(Screen.ProjectItems, f.state.screen.value)
        f.scope.cancel()
    }

    @Test
    fun shortcutMapping() {
        assertEquals(NavShortcut.BACK, navShortcut(Key.DirectionLeft, true, alt = true, meta = false, mac = false))
        assertEquals(NavShortcut.FORWARD, navShortcut(Key.DirectionRight, true, alt = true, meta = false, mac = false))
        assertEquals(NavShortcut.BACK, navShortcut(Key.LeftBracket, true, alt = false, meta = true, mac = true))
        assertEquals(NavShortcut.FORWARD, navShortcut(Key.RightBracket, true, alt = false, meta = true, mac = true))
        assertEquals(null, navShortcut(Key.DirectionLeft, true, alt = false, meta = false, mac = false))
    }
}
