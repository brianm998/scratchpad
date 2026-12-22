package scratchpad.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMultiModalInput
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ProjectNewItemButtonTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val db = DatabaseFactory.open(Files.createTempDirectory("scratchpad-test").toFile())
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val a = projects.create("Alpha")
        val b = projects.create("Beta project with a very long name that cannot possibly fit on one line of the pane")
        val c = projects.create("Gamma")
        val state = AppState(projects, StatusRepository(db), items, FakeClipboard(), scope)

        fun count(projectId: Long) = projects.list().first { it.project.id == projectId }.itemCount.toInt()
        fun select(vararg ids: Long) = ids.forEachIndexed { i, id -> state.clickProject(id, toggle = i > 0, range = false) }
    }

    private val modifier = if (System.getProperty("os.name").lowercase().contains("mac")) Key.MetaLeft else Key.CtrlLeft

    private fun ComposeUiTest.clickHolding(tag: String, key: Key) {
        onNodeWithTag(tag).performMultiModalInput {
            key { keyDown(key) }
            mouse { click() }
            key { keyUp(key) }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.assertNewItemOpen(f: Fixture, projectId: Long) {
        waitForIdle()
        val id = (f.state.screen.value as Screen.ItemEdit).itemId
        val item = f.items.get(id)!!
        assertEquals(projectId, item.projectId)
        assertEquals("", item.title)
        assertEquals("", item.body)
        onNodeWithTag("edit-title").assertIsFocused()
    }

    @Test
    fun everyRowHasAButtonRightOfItsCount() = runComposeUiTest {
        val f = Fixture()
        setContent { App(f.state) }
        waitForIdle()
        for (p in listOf(f.a, f.b, f.c)) {
            val button = onNodeWithTag("project-new-item-${p.id}")
            button.assertIsDisplayed()
            button.assertContentDescriptionEquals("New item in ${p.name}")
            val bounds = button.fetchSemanticsNode().boundsInRoot
            val count = onNodeWithTag("project-count-${p.id}", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue(bounds.left >= count.right, "button $bounds, count $count")
            assertEquals(bounds.width, bounds.height)
        }
        f.scope.cancel()
    }

    @Test
    fun clickingSelectsAnUnselectedProjectAndOpensANewItem() = runComposeUiTest {
        val f = Fixture()
        f.select(f.a.id, f.c.id)
        setContent { App(f.state) }
        onNodeWithTag("project-new-item-${f.b.id}").performClick()
        assertNewItemOpen(f, f.b.id)
        assertEquals(setOf(f.b.id), f.state.selection.value.ids)
        assertEquals(1, f.count(f.b.id))
        f.scope.cancel()
    }

    @Test
    fun clickingKeepsAMultiSelection() = runComposeUiTest {
        val f = Fixture()
        f.select(f.a.id, f.c.id)
        setContent { App(f.state) }
        onNodeWithTag("project-new-item-${f.c.id}").performClick()
        assertNewItemOpen(f, f.c.id)
        assertEquals(setOf(f.a.id, f.c.id), f.state.selection.value.ids)
        f.scope.cancel()
    }

    @Test
    fun clickingWorksFromSettingsAndFromAnotherItem() = runComposeUiTest {
        val f = Fixture()
        f.select(f.a.id)
        setContent { App(f.state) }
        f.state.openSettings()
        waitForIdle()
        onNodeWithTag("project-new-item-${f.a.id}").performClick()
        assertNewItemOpen(f, f.a.id)
        val first = f.state.screen.value
        onNodeWithTag("project-new-item-${f.a.id}").performClick()
        assertNewItemOpen(f, f.a.id)
        assertTrue(first != f.state.screen.value)
        assertEquals(2, f.count(f.a.id))
        f.scope.cancel()
    }

    @Test
    fun modifierClicksOnTheButtonDoNotToggleOrExtend() = runComposeUiTest {
        val f = Fixture()
        f.select(f.a.id)
        setContent { App(f.state) }
        // The row itself does see the modifiers.
        clickHolding("project-${f.c.id}", modifier)
        assertEquals(setOf(f.a.id, f.c.id), f.state.selection.value.ids)

        clickHolding("project-new-item-${f.c.id}", modifier)
        assertNewItemOpen(f, f.c.id)
        assertEquals(setOf(f.a.id, f.c.id), f.state.selection.value.ids)

        f.select(f.a.id)
        clickHolding("project-new-item-${f.c.id}", Key.ShiftLeft)
        assertNewItemOpen(f, f.c.id)
        assertEquals(setOf(f.c.id), f.state.selection.value.ids)

        f.select(f.a.id)
        clickHolding("project-${f.c.id}", Key.ShiftLeft)
        assertEquals(setOf(f.a.id, f.b.id, f.c.id), f.state.selection.value.ids)
        f.scope.cancel()
    }

    @Test
    fun doubleClickingTheButtonStaysOnTheNewItem() = runComposeUiTest {
        val f = Fixture()
        setContent { App(f.state) }
        onNodeWithTag("project-new-item-${f.a.id}").performMultiModalInput { mouse { doubleClick() } }
        waitForIdle()
        assertTrue(f.state.screen.value is Screen.ItemEdit)
        f.scope.cancel()
    }
}
