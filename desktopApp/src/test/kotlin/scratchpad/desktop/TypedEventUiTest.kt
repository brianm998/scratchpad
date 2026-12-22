package scratchpad.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.runComposeUiTest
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
import java.awt.event.KeyEvent as AwtKeyEvent

/**
 * Sends what macOS sends for a key: press, typed character, release. `pressKey` leaves out
 * the typed event, which is the one that inserts text.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class TypedEventUiTest {
    /** Opens a new item holding [title] and [body] in [mode] with the Mac keymap. */
    private fun withItem(mode: EditingMode, title: String, body: String, block: ComposeUiTest.(AppState) -> Unit) =
        runComposeUiTest {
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
            setContent { App(state, true) }
            state.clickProject(project.id, toggle = false, range = false)
            waitForIdle()
            state.openItem(item.id)
            waitForIdle()
            block(state)
            scope.cancel()
        }

    private val source = object : java.awt.Component() {}

    /** The full event sequence for [key] producing [char], with the field [tag] focused. */
    private fun ComposeUiTest.type(
        tag: String,
        key: Key,
        code: Int,
        char: Char,
        ctrl: Boolean = false,
        alt: Boolean = false,
        shift: Boolean = false,
    ) {
        val modifiers = (if (ctrl) AwtKeyEvent.CTRL_DOWN_MASK else 0) or
            (if (alt) AwtKeyEvent.ALT_DOWN_MASK else 0) or
            (if (shift) AwtKeyEvent.SHIFT_DOWN_MASK else 0)
        fun send(k: Key, type: KeyEventType, id: Int, keyCode: Int) {
            onNodeWithTag(tag).performKeyPress(
                KeyEvent(
                    k, type, char.code,
                    isCtrlPressed = ctrl, isAltPressed = alt, isShiftPressed = shift,
                    nativeEvent = AwtKeyEvent(source, id, 0L, modifiers, keyCode, char),
                ),
            )
        }
        send(key, KeyEventType.KeyDown, AwtKeyEvent.KEY_PRESSED, code)
        waitForIdle()
        // A consumed key may have moved focus: the typed event goes wherever focus is now.
        val focusedTag = listOf("edit-title", "edit-body").first { t ->
            runCatching { onNodeWithTag(t).assertIsFocused() }.isSuccess
        }
        onNodeWithTag(focusedTag).performKeyPress(
            KeyEvent(
                Key.Unknown, KeyEventType.Unknown, char.code,
                isCtrlPressed = ctrl, isAltPressed = alt, isShiftPressed = shift,
                nativeEvent = AwtKeyEvent(source, AwtKeyEvent.KEY_TYPED, 0L, modifiers, AwtKeyEvent.VK_UNDEFINED, char),
            ),
        )
        waitForIdle()
        onNodeWithTag(focusedTag).performKeyPress(
            KeyEvent(
                key, KeyEventType.KeyUp, char.code,
                isCtrlPressed = ctrl, isAltPressed = alt, isShiftPressed = shift,
                nativeEvent = AwtKeyEvent(source, AwtKeyEvent.KEY_RELEASED, 0L, modifiers, code, char),
            ),
        )
        waitForIdle()
    }

    private fun ComposeUiTest.altF(tag: String) = type(tag, Key.F, AwtKeyEvent.VK_F, 'ƒ', alt = true)
    private fun ComposeUiTest.altB(tag: String) = type(tag, Key.B, AwtKeyEvent.VK_B, '∫', alt = true)
    private fun ComposeUiTest.h(tag: String) = type(tag, Key.H, AwtKeyEvent.VK_H, 'h')
    private fun ComposeUiTest.x(tag: String) = type(tag, Key.X, AwtKeyEvent.VK_X, 'x')

    private fun ComposeUiTest.focus(tag: String, at: Int) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
        onNodeWithTag(tag).performTextInputSelection(TextRange(at))
        waitForIdle()
    }

    private fun AppState.text(tag: String) = if (tag == "edit-title") editSource!!.title else editSource!!.body

    private fun AppState.check(tag: String, text: String, cursor: Int) {
        assertEquals(text, text(tag).text, tag)
        assertEquals(TextRange(cursor), text(tag).selection, tag)
    }

    @Test
    fun typedEventOfAnUnconsumedKeyInserts() = withItem(EditingMode.NATIVE, "ab", "cd") { state ->
        // Guards the helper itself: without this the other tests could pass by sending nothing.
        focus("edit-body", 1)
        h("edit-body")
        state.check("edit-body", "chd", 2)
    }

    @Test
    fun altFAndAltBMoveByWordAndInsertNothing() = withItem(EditingMode.EMACS, "foo-bar baz", "foo-bar baz") { state ->
        for (tag in listOf("edit-title", "edit-body")) {
            focus(tag, 0)
            altF(tag)
            state.check(tag, "foo-bar baz", 7)
            altF(tag)
            state.check(tag, "foo-bar baz", 11)
            altB(tag)
            state.check(tag, "foo-bar baz", 8)
            altB(tag)
            state.check(tag, "foo-bar baz", 0)
        }
    }

    @Test
    fun ctrlXHInsertsNoH() = withItem(EditingMode.EMACS, "Title", "abc") { state ->
        focus("edit-body", 1)
        type("edit-body", Key.X, AwtKeyEvent.VK_X, '\u0018', ctrl = true)
        h("edit-body")
        assertEquals("abc", state.text("edit-body").text)
    }

    @Test
    fun aKeyTypedAfterAConsumedOneAndAnUnusedOptionKeyStillType() {
        for (mode in EditingMode.entries) withItem(mode, "Title", "abc") { state ->
            focus("edit-body", 0)
            if (mode == EditingMode.VI) type("edit-body", Key.I, AwtKeyEvent.VK_I, 'i')
            if (mode == EditingMode.EMACS) altF("edit-body")
            onNodeWithTag("edit-body").performTextInputSelection(TextRange(0))
            h("edit-body")
            type("edit-body", Key.S, AwtKeyEvent.VK_S, 'ß', alt = true)
            assertEquals("hßabc", state.text("edit-body").text, "mode $mode")
        }
    }

    @Test
    fun viNormalModeKeysInsertNothing() = withItem(EditingMode.VI, "Title", "abc") { state ->
        for ((tag, text) in listOf("edit-title" to "Title", "edit-body" to "abc")) {
            focus(tag, 1)
            h(tag)
            assertEquals(text, state.text(tag).text, tag)
            // The vi block cursor is a selection of the character it sits on.
            assertEquals(TextRange(0, 1), state.text(tag).selection, tag)
            x(tag)
            assertEquals(text.drop(1), state.text(tag).text, tag)
        }
    }

    @Test
    fun viKeyThatMovesFocusInsertsNothingInEitherField() = withItem(EditingMode.VI, "Title", "abc") { state ->
        focus("edit-title", 0)
        type("edit-title", Key.J, AwtKeyEvent.VK_J, 'j')
        onNodeWithTag("edit-body").assertIsFocused()
        assertEquals("Title", state.text("edit-title").text)
        assertEquals("abc", state.text("edit-body").text)
        onNodeWithTag("edit-body").performTextInputSelection(TextRange(0))
        type("edit-body", Key.K, AwtKeyEvent.VK_K, 'k')
        onNodeWithTag("edit-title").assertIsFocused()
        assertEquals("Title", state.text("edit-title").text)
        assertEquals("abc", state.text("edit-body").text)
    }
}
