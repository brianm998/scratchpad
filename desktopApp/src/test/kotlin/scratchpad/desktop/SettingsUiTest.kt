package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class SettingsUiTest {
    @Test
    fun settingsFlow() = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val statuses = StatusRepository(db)
        val settings = SettingsRepository(db)
        val state = AppState(
            ProjectRepository(db), statuses, ItemRepository(db), FakeClipboard(), scope,
            navRepo = NavStateRepository(db), settingsRepo = settings, dataDir = dir,
        )
        setContent { App(state) }
        onNodeWithTag("settings-button").performClick()
        waitForIdle()
        assertEquals(Screen.Settings, state.screen.value)

        onNodeWithTag("mode-emacs").performClick()
        waitForIdle()
        assertEquals(EditingMode.EMACS, state.editingMode.value)
        assertEquals(EditingMode.EMACS, settings.editingMode())

        onNodeWithTag("status-add").performClick()
        onNodeWithTag("name-dialog-field").performTextInput("review")
        onNodeWithTag("name-dialog-confirm").performClick()
        waitForIdle()
        assertNotNull(statuses.list().firstOrNull { it.name == "review" })

        onNodeWithTag("status-rename-review").performClick()
        onNodeWithTag("name-dialog-field").performTextReplacement("review2")
        onNodeWithTag("name-dialog-confirm").performClick()
        waitForIdle()
        assertNotNull(statuses.list().firstOrNull { it.name == "review2" })

        onNodeWithTag("status-delete-review2").performClick()
        waitForIdle()
        assertNull(statuses.list().firstOrNull { it.name == "review2" })

        onNodeWithTag("nav-back").performClick()
        waitForIdle()
        assertEquals(Screen.ProjectItems, state.screen.value)
        scope.cancel()
    }
}
