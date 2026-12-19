package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.performTextInput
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
class AppTest {
    private val clipboard = FakeClipboard()

    private fun newState(scope: CoroutineScope): AppState {
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        return AppState(ProjectRepository(db), StatusRepository(db), ItemRepository(db), clipboard, scope)
    }

    @Test
    fun createsProjectFromNewProjectRow() = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val state = newState(scope)
        setContent { App(state) }
        onNodeWithText("+ New project").performClick()
        onNodeWithTag("new-project-field").performTextInput("Alpha")
        onNodeWithTag("new-project-field").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        val id = state.projects.value.single().project.id
        onNodeWithTag("project-count-$id").assertTextEquals("0")
        assertEquals(setOf(id), state.selection.value.ids)
        scope.cancel()
    }

    @Test
    fun togglingStatusFilterUpdatesState() = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val state = newState(scope)
        val done = state.statuses.value.first { it.name == "done" }
        assertTrue(done.id !in state.filter.value.statusIds)
        setContent { App(state) }
        onNodeWithTag("status-filter").performClick()
        onNodeWithText("done").performClick()
        waitForIdle()
        assertTrue(done.id in state.filter.value.statusIds)
        scope.cancel()
    }

    @Test
    fun rendersTopBarOffscreen() = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        setContent { App(newState(scope)) }
        onNodeWithText("+ New project").assertIsDisplayed()
        scope.cancel()
    }
}
