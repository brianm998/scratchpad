package scratchpad.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import scratchpad.desktop.ui.edit.MATCH_COLOR
import scratchpad.desktop.ui.edit.LAZY_MATCH_COLOR
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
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
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import java.awt.event.KeyEvent as AwtKeyEvent

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class EmacsSearchUiTest {
    private fun withItem(
        title: String,
        body: String,
        mac: Boolean = true,
        mode: EditingMode = EditingMode.EMACS,
        block: ComposeUiTest.(AppState) -> Unit,
    ) = runComposeUiTest {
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
        val item = items.create(project.id, title, body)
        state.setEditingMode(mode)
        setContent { App(state, mac) }
        state.clickProject(project.id, toggle = false, range = false)
        waitForIdle()
        state.openItem(item.id)
        waitForIdle()
        block(state)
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

    /** Clicks the field, then puts the cursor at [at]. */
    private fun ComposeUiTest.focus(tag: String, at: Int = 0) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
        onNodeWithTag(tag).performTextInputSelection(TextRange(at))
        waitForIdle()
    }

    private fun ComposeUiTest.onAllNodesWithTagCount(tag: String) =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().size

    private fun AppState.body() = editSource!!.body
    private fun AppState.title() = editSource!!.title

    private fun ComposeUiTest.type(tag: String, text: String) {
        for (c in text) press(tag, Key(java.awt.event.KeyEvent.getExtendedKeyCodeForChar(c.code)))
    }

    private fun ComposeUiTest.promptText(tag: String) =
        onNodeWithTag(tag).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString("") { it.text }

    /** Whether any pixel of the field shows [color]. */
    private fun ComposeUiTest.shows(tag: String, color: Color): Boolean {
        val img = onNodeWithTag(tag).captureToImage()
        val px = IntArray(img.width * img.height)
        img.readPixels(px, 0, 0, img.width, img.height)
        return px.any { it == color.toArgb() }
    }

    @Test
    fun promptFormsInTitleAndBody() = withItem("foo bar foo", "foo bar foo") { state ->
        for ((tag, prompt) in listOf("edit-body" to "isearch-prompt-body", "edit-title" to "isearch-prompt-title")) {
            focus(tag)
            ctrl(tag, Key.S)
            assertEquals("I-search: ", promptText(prompt), tag)
            type(tag, "foo")
            assertEquals("I-search: foo", promptText(prompt))
            ctrl(tag, Key.S)
            ctrl(tag, Key.S)
            assertEquals("Failing I-search: foo", promptText(prompt))
            ctrl(tag, Key.S)
            assertEquals("Wrapped I-search: foo", promptText(prompt))
            type(tag, "x")
            assertEquals("Failing wrapped I-search: foox", promptText(prompt))
            ctrl(tag, Key.G); ctrl(tag, Key.G)
            assertEquals(0, onAllNodesWithTagCount(prompt))

            focus(tag, 0)
            ctrl(tag, Key.R)
            assertEquals("I-search backward: ", promptText(prompt))
            type(tag, "foo")
            assertEquals("Failing I-search backward: foo", promptText(prompt))
            ctrl(tag, Key.R)
            assertEquals("Wrapped I-search backward: foo", promptText(prompt))
            type(tag, "x")
            assertEquals("Failing wrapped I-search backward: foox", promptText(prompt))
            press(tag, Key.Enter)
            assertEquals(0, onAllNodesWithTagCount(prompt))
        }
        assertEquals("foo bar foo", state.body().text)
        assertEquals("foo bar foo", state.title().text)
    }

    @Test
    fun matchesAreHighlightedAndHighlightGoesAway() = withItem("T", "foo bar foo baz foo") { _ ->
        focus("edit-body")
        assertTrue(!shows("edit-body", MATCH_COLOR))
        ctrl("edit-body", Key.S)
        type("edit-body", "foo")
        assertTrue(shows("edit-body", MATCH_COLOR), "current match")
        assertTrue(shows("edit-body", LAZY_MATCH_COLOR), "other matches")
        press("edit-body", Key.Enter)
        assertTrue(!shows("edit-body", MATCH_COLOR))
        assertTrue(!shows("edit-body", LAZY_MATCH_COLOR))
    }

    @Test
    fun matchOffScreenIsScrolledIntoViewBothWays() {
        val body = (1..300).joinToString("\n") { if (it == 280) "needle here" else "line $it" }
        withItem("T", body) { state ->
            focus("edit-body")
            ctrl("edit-body", Key.S)
            type("edit-body", "needle")
            assertEquals(body.indexOf("needle") + 6, state.body().selection.start)
            assertTrue(shows("edit-body", MATCH_COLOR), "forward match visible")
            press("edit-body", Key.Enter)
            // back to the top, then search backward from the end
            focus("edit-body", 0)
            onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.A) } }
            focus("edit-body", body.length)
            ctrl("edit-body", Key.R)
            type("edit-body", "needle")
            assertEquals(body.indexOf("needle"), state.body().selection.start)
            assertTrue(shows("edit-body", MATCH_COLOR), "backward match visible")
        }
    }

    @Test
    fun clickKeepsNewCursor() = withItem("T", "hello world") { state ->
        focus("edit-body")
        ctrl("edit-body", Key.S)
        type("edit-body", "wor")
        onNodeWithTag("edit-body").performTextInputSelection(TextRange(2))
        waitForIdle()
        assertEquals(0, onAllNodesWithTagCount("isearch-prompt-body"))
        assertEquals(2, state.body().selection.start)
    }
}
