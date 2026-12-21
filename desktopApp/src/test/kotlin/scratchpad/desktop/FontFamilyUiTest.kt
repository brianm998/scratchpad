package scratchpad.desktop

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.desktop.ui.resolveFamilyName
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.shared.settings.SettingsRepository
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class FontFamilyUiTest {
    private fun family(node: SemanticsNodeInteraction): FontFamily? {
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!(results)
        return results.first().layoutInput.style.fontFamily
    }

    @Test
    fun resolver() {
        val installed = listOf("A", "Menlo", "B")
        assertEquals("B", resolveFamilyName("B", installed, listOf("Menlo")))
        assertEquals("Menlo", resolveFamilyName("", installed, listOf("Consolas", "Menlo")))
        assertEquals("Menlo", resolveFamilyName("Gone", installed, listOf("Menlo")))
        assertNull(resolveFamilyName("Gone", installed, listOf("Consolas")))
    }

    @Test
    fun familyAppliesLiveAndFallsBack() = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val settings = SettingsRepository(db)
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val project = projects.create("Alpha")
        val item = items.create(project.id, "Hello")
        settings.setFontFamily("No Such Family 12345")
        val state = AppState(
            projects, StatusRepository(db), items, FakeClipboard(), scope, settingsRepo = settings, dataDir = dir,
        )
        state.clickProject(project.id, toggle = false, range = false)
        setContent { App(state) }
        waitForIdle()

        // Unknown stored family falls back to the default.
        val default = state.fonts.family.value
        assertEquals(default, family(onNodeWithTag("item-title-${item.id}", useUnmergedTree = true)))

        state.newItem(project.id)
        waitForIdle()
        assertEquals(default, family(onNodeWithTag("edit-title")))
        assertEquals(default, family(onNodeWithTag("edit-body")))

        // Changing the stored family applies live.
        val other = state.fonts.installed.families.firstOrNull { name ->
            name != "Menlo" && name != "Consolas" && name != "DejaVu Sans Mono"
        }
        if (other != null) {
            state.fonts.setFamily(other)
            waitForIdle()
            assertNotEquals(default, state.fonts.family.value)
            assertEquals(state.fonts.family.value, family(onNodeWithTag("edit-title")))
            assertEquals(other, settings.fontFamily())
        }
        scope.cancel()
    }
}
