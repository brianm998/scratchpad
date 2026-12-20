package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.assertIsFocused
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
class EditItemLayoutTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val state = AppState(projects, StatusRepository(db), items, FakeClipboard(), scope)
        val project = projects.create("Alpha")
    }

    @Test
    fun buttonsAboveTitleAboveBody() = runComposeUiTest {
        val f = Fixture()
        val item = f.items.create(f.project.id, "t")
        setContent { App(f.state) }
        f.state.openItem(item.id)
        waitForIdle()
        val copy = onNodeWithTag("edit-copy").fetchSemanticsNode().boundsInRoot
        val title = onNodeWithTag("edit-title").fetchSemanticsNode().boundsInRoot
        val body = onNodeWithTag("edit-body").fetchSemanticsNode().boundsInRoot
        assertTrue(copy.bottom <= title.top + 1f, "buttons above title")
        assertTrue(title.bottom <= body.top + 1f, "title above body")
        f.scope.cancel()
    }

    @Test
    fun titleFocusedOnOpenWithoutClick() = runComposeUiTest {
        val f = Fixture()
        val item = f.items.create(f.project.id, "ab")
        setContent { App(f.state) }
        f.state.openItem(item.id)
        waitForIdle()
        onNodeWithTag("edit-title").assertIsFocused()
        onNodeWithTag("edit-title").performTextInput("X")
        waitForIdle()
        assertEquals("abX", f.state.editSource!!.title.text)
        f.scope.cancel()
    }
}
