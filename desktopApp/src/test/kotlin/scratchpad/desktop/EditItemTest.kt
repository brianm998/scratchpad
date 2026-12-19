package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.model.Priority
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class EditItemTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val clipboard = FakeClipboard()
        val dir: File = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val projects = ProjectRepository(db)
        val statuses = StatusRepository(db)
        val items = ItemRepository(db)
        val state = AppState(projects, statuses, items, clipboard, scope)
        val project = projects.create("Alpha")
    }

    private fun eventually(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 5000
        while (!check() && System.currentTimeMillis() < end) Thread.sleep(25)
        assertTrue(check(), "condition not reached")
    }

    @Test
    fun typeCopyAutosaveAndSurviveRestart() = runComposeUiTest {
        val f = Fixture()
        setContent { App(f.state) }
        f.state.newItem(f.project.id)
        waitForIdle()
        val id = (f.state.screen.value as Screen.ItemEdit).itemId
        onNodeWithTag("edit-title").performTextInput("Title")
        onNodeWithTag("edit-body").performTextInput("Body")
        onNodeWithTag("edit-copy").performClick()
        assertEquals(
            "# Title\n\nBody\n\n" + scratchpad.shared.settings.SettingsRepository.DEFAULT_TRAILING_COMMENT,
            f.clipboard.copied,
        )
        eventually { f.items.get(id)?.let { it.title == "Title" && it.body == "Body" } == true }
        val reopened = ItemRepository(DatabaseFactory.open(f.dir)).get(id)!!
        assertEquals("Title", reopened.title)
        assertEquals("Body", reopened.body)
        f.scope.cancel()
    }

    @Test
    fun pickersUpdateDatabase() = runComposeUiTest {
        val f = Fixture()
        val item = f.items.create(f.project.id)
        val high = f.statuses.add("review")
        setContent { App(f.state) }
        f.state.openItem(item.id)
        waitForIdle()

        onNodeWithTag("priority-picker").performClick()
        onNodeWithTag("priority-picker-option-URGENT").performClick()
        assertEquals(Priority.URGENT, f.items.get(item.id)!!.priority)

        onNodeWithTag("status-picker").performClick()
        onNodeWithTag("status-picker-option-${high.id}").performClick()
        assertEquals(high.id, f.items.get(item.id)!!.statusId)

        onNodeWithTag("status-picker").performClick()
        onNodeWithTag("status-picker-new").performClick()
        onNodeWithTag("new-name-field").performTextInput("blocked")
        onNodeWithTag("new-name-confirm").performClick()
        waitForIdle()
        val blocked = f.statuses.list().first { it.name == "blocked" }
        assertEquals(blocked.id, f.items.get(item.id)!!.statusId)

        onNodeWithTag("project-picker").performClick()
        onNodeWithTag("project-picker-new").performClick()
        onNodeWithTag("new-name-field").performTextInput("Beta")
        onNodeWithTag("new-name-confirm").performClick()
        waitForIdle()
        val beta = f.projects.list().first { it.project.name == "Beta" }.project
        assertEquals(beta.id, f.items.get(item.id)!!.projectId)
        f.scope.cancel()
    }

    @Test
    fun completeShowsUndoAndUndoRestoresStatus() = runComposeUiTest {
        val f = Fixture()
        val item = f.items.create(f.project.id)
        setContent { App(f.state) }
        f.state.openItem(item.id)
        waitForIdle()
        onNodeWithTag("edit-complete").performClick()
        waitForIdle()
        val done = f.statuses.doneStatus().id
        assertEquals(done, f.items.get(item.id)!!.statusId)
        onNodeWithText("Undo").performClick()
        waitForIdle()
        assertEquals(item.statusId, f.items.get(item.id)!!.statusId)
        f.scope.cancel()
    }
}
