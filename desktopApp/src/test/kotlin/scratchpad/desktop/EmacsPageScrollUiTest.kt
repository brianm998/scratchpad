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
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.nav.NavStateRepository
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.shared.settings.EditingMode
import scratchpad.shared.settings.SettingsRepository
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class EmacsPageScrollUiTest {
    @Test
    fun ctrlVMovesCaretDownAndAltVBackInLongBody() = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val projects = ProjectRepository(db)
        val settings = SettingsRepository(db)
        val state = AppState(
            projects, StatusRepository(db), ItemRepository(db), FakeClipboard(), scope,
            navRepo = NavStateRepository(db), settingsRepo = settings, dataDir = dir,
        )
        val project = projects.create("Alpha")
        val body = (1..300).joinToString("\n") { "line $it" }
        val item = ItemRepository(db).create(project.id, "Title", body)
        state.setEditingMode(EditingMode.EMACS)
        setContent { App(state, false) }
        state.clickProject(project.id, toggle = false, range = false)
        waitForIdle()
        state.openItem(item.id)
        waitForIdle()
        onNodeWithTag("edit-body").performClick()
        onNodeWithTag("edit-body").performKeyInput { pressKey(Key.MoveHome, 0) }
        onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.A) } }
        waitForIdle()
        val start = state.editSource!!.body.selection.start
        onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.V) } }
        waitForIdle()
        val down = state.editSource!!.body.selection.start
        assertTrue(down > start, "C-v should move down: $start -> $down")
        onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.V) } }
        waitForIdle()
        val up = state.editSource!!.body.selection.start
        assertTrue(up < down, "M-v should move up: $down -> $up")
        scope.cancel()
    }
}
