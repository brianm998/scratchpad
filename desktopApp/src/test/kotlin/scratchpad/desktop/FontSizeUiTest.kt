package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.height
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.shared.settings.FontSize
import scratchpad.shared.settings.SettingsRepository
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FontSizeUiTest {
    @Test
    fun rowsAreNotClippedAtAnySize() = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val settings = SettingsRepository(db)
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val project = projects.create("Alpha")
        val item = items.create(project.id, "Hello")
        val state = AppState(
            projects, StatusRepository(db), items, FakeClipboard(), scope, settingsRepo = settings, dataDir = dir,
        )
        state.clickProject(project.id, toggle = false, range = false)
        setContent { App(state) }
        waitForIdle()

        for (size in listOf(8, FontSize.DEFAULT, 48)) {
            state.fonts.setSize(size)
            waitForIdle()
            assertEquals(size, settings.fontSize())
            val row = onNodeWithTag("item-row-${item.id}").getUnclippedBoundsInRoot()
            val title = onNodeWithTag("item-title-${item.id}", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(row.height >= title.height, "row clipped title at size $size")
            assertTrue(row.height.value >= 52f)
            onNodeWithTag("settings-button").assertExists()
        }
        state.fonts.reset()
        assertEquals(FontSize.DEFAULT, state.fonts.size.value)
        state.fonts.bigger()
        assertEquals(FontSize.DEFAULT + 1, settings.fontSize())
        scope.cancel()
    }
}
