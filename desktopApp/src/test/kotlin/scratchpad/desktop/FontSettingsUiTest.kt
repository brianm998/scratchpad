package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.shared.settings.FontSize
import scratchpad.shared.settings.SettingsRepository
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class FontSettingsUiTest {
    @Test
    fun controlsDriveSettings() = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val settings = SettingsRepository(db)
        val state = AppState(
            ProjectRepository(db), StatusRepository(db), ItemRepository(db), FakeClipboard(), scope,
            settingsRepo = settings, dataDir = dir,
        )
        setContent { App(state) }
        onNodeWithTag("settings-button").performClick()
        waitForIdle()

        onNodeWithTag("font-bigger").performClick()
        waitForIdle()
        assertEquals(FontSize.DEFAULT + 1, settings.fontSize())
        onNodeWithTag("font-smaller").performClick()
        onNodeWithTag("font-smaller").performClick()
        waitForIdle()
        assertEquals(FontSize.DEFAULT - 1, settings.fontSize())

        onNodeWithTag("font-size-field").performTextReplacement("20")
        waitForIdle()
        assertEquals(20, settings.fontSize())
        onNodeWithTag("font-size-field").performTextReplacement("99")
        waitForIdle()
        assertEquals(FontSize.MAX, settings.fontSize())

        state.fonts.bigger()
        state.fonts.setSize(30)
        waitForIdle()
        onNodeWithTag("font-size-field").assertTextContains("30")

        onNodeWithTag("font-reset").performClick()
        waitForIdle()
        assertEquals(FontSize.DEFAULT, settings.fontSize())

        val family = state.fonts.installed.families.first()
        onNodeWithTag("font-family").performClick()
        onNodeWithTag("font-family-option-$family").performScrollTo().performClick()
        waitForIdle()
        assertEquals(family, settings.fontFamily())
        onNodeWithTag("font-family").performClick()
        onNodeWithTag("font-family-default").performScrollTo().performClick()
        waitForIdle()
        assertEquals("", settings.fontFamily())
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }
}
