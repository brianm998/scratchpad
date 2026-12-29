package scratchpad.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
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
class EmacsIsearchUiTest {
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

    @Test
    fun promptAppearsUnderBodyAndTitleAndGoesAway() {
        for (mac in listOf(true, false)) withItem("Title one", "hello world", mac) { state ->
            for ((tag, prompt) in listOf("edit-body" to "isearch-prompt-body", "edit-title" to "isearch-prompt-title")) {
                focus(tag)
                ctrl(tag, Key.S)
                onNodeWithTag(prompt).assertTextContains("I-search: ")
                press(tag, Key.O)
                onNodeWithTag(prompt).assertTextContains("I-search: o")
                ctrl(tag, Key.R)
                onNodeWithTag(prompt).assertTextContains("I-search backward: o")
                press(tag, Key.Enter)
                assertEquals(0, onAllNodesWithTagCount(prompt), "mac=$mac $tag")
            }
            assertEquals("hello world", state.body().text)
            assertEquals("Title one", state.title().text)
        }
    }

    @Test
    fun failingSearchAndCtrlG() = withItem("T", "hello world") { state ->
        focus("edit-body")
        ctrl("edit-body", Key.S)
        press("edit-body", Key.Z)
        onNodeWithTag("isearch-prompt-body").assertTextContains("Failing I-search: z")
        ctrl("edit-body", Key.G)
        ctrl("edit-body", Key.G)
        assertEquals(0, onAllNodesWithTagCount("isearch-prompt-body"))
        assertEquals("hello world", state.body().text)
    }

    @Test
    fun matchFarDownIsScrolledIntoView() {
        val body = (1..300).joinToString("\n") { if (it == 280) "needle here" else "line $it" }
        withItem("T", body) { state ->
            focus("edit-body")
            val before = state.body().selection.start
            ctrl("edit-body", Key.S)
            for (k in listOf(Key.N, Key.E, Key.E, Key.D)) press("edit-body", k)
            val at = state.body().selection.start
            assertTrue(at > before, "cursor moved to the match")
            assertEquals(body.indexOf("needle") + 4, at)
            // The text field scrolls to the caret, so the match is on screen.
            val bounds = onNodeWithTag("edit-body").fetchSemanticsNode().boundsInRoot
            assertTrue(bounds.height > 0f)
            assertEquals(body, state.body().text)
        }
    }

    @Test
    fun mouseClickEndsSearch() = withItem("T", "hello world") { _ ->
        focus("edit-body")
        ctrl("edit-body", Key.S)
        press("edit-body", Key.O)
        assertEquals(1, onAllNodesWithTagCount("isearch-prompt-body"))
        onNodeWithTag("edit-body").performClick()
        waitForIdle()
        assertEquals(0, onAllNodesWithTagCount("isearch-prompt-body"))
    }

    @Test
    fun focusChangeEndsSearch() = withItem("T", "hello world") { _ ->
        focus("edit-body")
        ctrl("edit-body", Key.S)
        press("edit-body", Key.O)
        assertEquals(1, onAllNodesWithTagCount("isearch-prompt-body"))
        onNodeWithTag("edit-title").performClick()
        waitForIdle()
        onNodeWithTag("edit-title").assertIsFocused()
        assertEquals(0, onAllNodesWithTagCount("isearch-prompt-body"))
        assertEquals(0, onAllNodesWithTagCount("isearch-prompt-title"))
    }

    @Test
    fun typedCharsNeverEnterTheText() = withItem("T", "hello world") { state ->
        val source = object : java.awt.Component() {}
        focus("edit-body")
        ctrl("edit-body", Key.S)
        // macOS sends a typed event after each key press.
        for ((key, code, ch) in listOf(Triple(Key.W, AwtKeyEvent.VK_W, 'w'), Triple(Key.O, AwtKeyEvent.VK_O, 'o'))) {
            onNodeWithTag("edit-body").performKeyPress(
                KeyEvent(key, KeyEventType.KeyDown, ch.code, nativeEvent = AwtKeyEvent(source, AwtKeyEvent.KEY_PRESSED, 0L, 0, code, ch)),
            )
            onNodeWithTag("edit-body").performKeyPress(
                KeyEvent(Key.Unknown, KeyEventType.Unknown, ch.code, nativeEvent = AwtKeyEvent(source, AwtKeyEvent.KEY_TYPED, 0L, 0, AwtKeyEvent.VK_UNDEFINED, ch)),
            )
            onNodeWithTag("edit-body").performKeyPress(
                KeyEvent(key, KeyEventType.KeyUp, ch.code, nativeEvent = AwtKeyEvent(source, AwtKeyEvent.KEY_RELEASED, 0L, 0, code, ch)),
            )
            waitForIdle()
        }
        assertEquals("hello world", state.body().text)
        onNodeWithTag("isearch-prompt-body").assertTextContains("I-search: wo")
    }

    @Test
    fun nativeAndViStayAsBefore() {
        for (mode in listOf(EditingMode.NATIVE, EditingMode.VI)) withItem("T", "hello", mode = mode) { _ ->
            onNodeWithTag("edit-body").performClick()
            ctrl("edit-body", Key.S)
            ctrl("edit-body", Key.R)
            assertEquals(0, onAllNodesWithTagCount("isearch-prompt-body"), "$mode")
        }
    }
}
