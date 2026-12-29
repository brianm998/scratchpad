package scratchpad.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class EmacsIsearchHistoryUiTest {
    private fun twoItems(block: ComposeUiTest.(AppState, Long, Long) -> Unit) = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val state = AppState(
            projects, StatusRepository(db), items, FakeClipboard(), scope,
            navRepo = NavStateRepository(db), settingsRepo = SettingsRepository(db), dataDir = dir,
        )
        val project = projects.create("Alpha")
        val first = items.create(project.id, "First wolf", "the quick wolf runs")
        val second = items.create(project.id, "Second", "another wolf here")
        state.setEditingMode(EditingMode.EMACS)
        setContent { App(state, true) }
        state.clickProject(project.id, toggle = false, range = false)
        waitForIdle()
        state.openItem(first.id)
        waitForIdle()
        block(state, first.id, second.id)
        scope.cancel()
    }

    private fun ComposeUiTest.ctrl(tag: String, key: Key) {
        onNodeWithTag(tag).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(key) } }
        waitForIdle()
    }

    private fun ComposeUiTest.press(tag: String, key: Key) {
        onNodeWithTag(tag).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun ComposeUiTest.focus(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
        onNodeWithTag(tag).performTextInputSelection(TextRange(0))
        waitForIdle()
    }

    private fun AppState.body() = editSource!!.body
    private fun AppState.title() = editSource!!.title

    @Test
    fun searchInOneItemIsRepeatedInAnother() = twoItems { state, _, second ->
        focus("edit-body")
        ctrl("edit-body", Key.S)
        for (k in listOf(Key.W, Key.O, Key.L, Key.F)) press("edit-body", k)
        press("edit-body", Key.Enter)
        assertEquals(listOf("wolf"), state.searchHistory.entries)

        state.openItem(second)
        waitForIdle()
        focus("edit-body")
        ctrl("edit-body", Key.S)
        ctrl("edit-body", Key.S)
        onNodeWithTag("isearch-body").assertTextContains("I-search: wolf")
        assertEquals("another wolf".length, state.body().selection.start)
    }

    @Test
    fun titleAndBodyShareTheHistory() = twoItems { state, _, _ ->
        focus("edit-body")
        ctrl("edit-body", Key.S)
        for (k in listOf(Key.W, Key.O, Key.L, Key.F)) press("edit-body", k)
        press("edit-body", Key.Enter)
        focus("edit-title")
        ctrl("edit-title", Key.S)
        ctrl("edit-title", Key.S)
        onNodeWithTag("isearch-title").assertTextContains("I-search: wolf")
        assertEquals("First wolf".length, state.title().selection.start)
        for (k in listOf(Key.Enter)) press("edit-title", k)

        // Ending a search by a mouse click records it too.
        focus("edit-body")
        ctrl("edit-body", Key.S)
        press("edit-body", Key.Q)
        onNodeWithTag("edit-body").performClick()
        waitForIdle()
        assertEquals(listOf("q", "wolf"), state.searchHistory.entries)
    }
}
