package scratchpad.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toPixelMap
import kotlin.test.assertTrue
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.desktop.platform.isMac
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.keys.ClipboardPort
import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.KeyHandler
import scratchpad.shared.keys.KeyHandlerFactory
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.KeyResult
import scratchpad.shared.keys.ModeState
import scratchpad.shared.nav.NavStateRepository
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.shared.settings.EditingMode
import scratchpad.shared.settings.SettingsRepository
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ModalFieldTest {
    /** Turns a typed plain `a` into `A`. */
    private object UppercaseA : KeyHandler {
        override fun handle(
            state: ModeState, input: KeyInput, text: EditorText, field: FieldKind, clipboard: ClipboardPort,
        ): KeyResult {
            if (input.key != "a" || input.ctrl || input.alt || input.cmd) return KeyResult(text, state, false)
            val t = text.text.substring(0, text.selectionStart) + "A" + text.text.substring(text.selectionEnd)
            return KeyResult(EditorText(t, text.selectionStart + 1), state, true)
        }
    }

    private class Fixture(factory: (EditingMode) -> KeyHandler) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val settings = SettingsRepository(db)
        val state = AppState(
            projects, StatusRepository(db), items, FakeClipboard(), scope,
            navRepo = NavStateRepository(db), settingsRepo = settings, keyHandlerFactory = factory,
        )
    }

    @Test
    fun handlerTransformsTypingInTitleAndBody() = runComposeUiTest {
        val f = Fixture { UppercaseA }
        val p = f.projects.create("Alpha")
        val item = f.items.create(p.id, "")
        setContent { App(f.state) }
        f.state.clickProject(p.id, toggle = false, range = false)
        waitForIdle()
        f.state.openItem(item.id)
        waitForIdle()

        onNodeWithTag("edit-title").performClick()
        onNodeWithTag("edit-title").performKeyInput { pressKey(Key.A); pressKey(Key.A) }
        waitForIdle()
        assertEquals("AA", f.state.editSource!!.title.text)

        onNodeWithTag("edit-body").performClick()
        onNodeWithTag("edit-body").performKeyInput { pressKey(Key.A) }
        waitForIdle()
        assertEquals("A", f.state.editSource!!.body.text)
        f.scope.cancel()
    }

    @Test
    fun navigationShortcutsWorkInEveryMode() = runComposeUiTest {
        val f = Fixture(KeyHandlerFactory::create)
        val p = f.projects.create("Alpha")
        val item = f.items.create(p.id, "t")
        setContent { App(f.state) }
        f.state.clickProject(p.id, toggle = false, range = false)
        waitForIdle()
        for (mode in EditingMode.entries) {
            f.state.setEditingMode(mode)
            f.state.openItem(item.id)
            waitForIdle()
            onNodeWithTag("edit-body").performClick()
            onNodeWithTag("edit-body").performKeyInput {
                if (isMac) withKeyDown(Key.MetaLeft) { pressKey(Key.LeftBracket) }
                else withKeyDown(Key.AltLeft) { pressKey(Key.DirectionLeft) }
            }
            waitForIdle()
            assertEquals(Screen.ProjectItems, f.state.screen.value, "mode $mode")
        }
        f.scope.cancel()
    }

    @Test
    fun emacsKillAndYankRestoresText() = runComposeUiTest {
        val f = Fixture(KeyHandlerFactory::create)
        val p = f.projects.create("Alpha")
        val item = f.items.create(p.id, "t")
        f.state.setEditingMode(EditingMode.EMACS)
        setContent { App(f.state) }
        f.state.clickProject(p.id, toggle = false, range = false)
        waitForIdle()
        f.state.openItem(item.id)
        waitForIdle()
        onNodeWithTag("edit-body").performClick()
        onNodeWithTag("edit-body").performTextInput("hello world")
        waitForIdle()
        onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.A) } }
        onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.K) } }
        waitForIdle()
        assertEquals("", f.state.editSource!!.body.text)
        onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Y) } }
        waitForIdle()
        assertEquals("hello world", f.state.editSource!!.body.text)
        f.scope.cancel()
    }

    @Test
    fun emacsMarkSelectsKillsAndYanks() = runComposeUiTest {
        org.junit.Assume.assumeTrue("emacs layout/highlight behaviour is checked on macOS only", isMac)
        val f = Fixture(KeyHandlerFactory::create)
        val p = f.projects.create("Alpha")
        val item = f.items.create(p.id, "t")
        f.state.setEditingMode(EditingMode.EMACS)
        setContent { App(f.state) }
        f.state.clickProject(p.id, toggle = false, range = false)
        waitForIdle()
        f.state.openItem(item.id)
        waitForIdle()
        onNodeWithTag("edit-body").performClick()
        onNodeWithTag("edit-body").performTextInput("hello world")
        waitForIdle()
        fun ctrl(k: Key) = onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(k) } }
        ctrl(Key.A)
        ctrl(Key.Spacebar)
        waitForIdle()
        onNodeWithTag("edit-body").assertIsFocused()
        repeat(5) { ctrl(Key.F) }
        waitForIdle()
        val marked = onNodeWithTag("edit-body").captureToImage().toPixelMap()
        ctrl(Key.G)
        waitForIdle()
        val plain = onNodeWithTag("edit-body").captureToImage().toPixelMap()
        var differing = 0
        for (x in 0 until marked.width) for (y in 0 until marked.height) if (marked[x, y] != plain[x, y]) differing++
        assertTrue(differing > 100, "region highlight not drawn: $differing pixels differ")
        ctrl(Key.A); ctrl(Key.Spacebar); repeat(5) { ctrl(Key.F) }
        waitForIdle()
        // The caret stays visible: the real selection is collapsed at point.
        assertEquals(5, f.state.editSource!!.body.selection.start)
        assertEquals(5, f.state.editSource!!.body.selection.end)
        ctrl(Key.W)
        waitForIdle()
        assertEquals(" world", f.state.editSource!!.body.text)
        ctrl(Key.E)
        ctrl(Key.Y)
        waitForIdle()
        assertEquals(" worldhello", f.state.editSource!!.body.text)
        f.scope.cancel()
    }

    @Test
    fun emacsCtrlNMovesByWrappedLine() = runComposeUiTest {
        org.junit.Assume.assumeTrue("emacs layout/highlight behaviour is checked on macOS only", isMac)
        val f = Fixture(KeyHandlerFactory::create)
        val p = f.projects.create("Alpha")
        val item = f.items.create(p.id, "t")
        f.state.setEditingMode(EditingMode.EMACS)
        setContent { App(f.state) }
        f.state.clickProject(p.id, toggle = false, range = false)
        waitForIdle()
        f.state.openItem(item.id)
        waitForIdle()
        onNodeWithTag("edit-body").performClick()
        onNodeWithTag("edit-body").performTextInput("word ".repeat(300))
        waitForIdle()
        fun ctrl(k: Key) = onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(k) } }
        ctrl(Key.A)
        f.state.editSource!!.body.selection.let { assertEquals(0, it.end) }
        ctrl(Key.N)
        waitForIdle()
        val down = f.state.editSource!!.body.selection.end
        assertTrue(down in 1 until 1500, "C-n should move to the next wrapped line, was $down")
        ctrl(Key.P)
        waitForIdle()
        assertEquals(0, f.state.editSource!!.body.selection.end)
        f.scope.cancel()
    }

    @Test
    fun viIndicatorSwitchesBetweenNormalAndInsert() = runComposeUiTest {
        val f = Fixture(KeyHandlerFactory::create)
        val p = f.projects.create("Alpha")
        val item = f.items.create(p.id, "title", "one\ntwo")
        setContent { App(f.state) }
        f.state.clickProject(p.id, toggle = false, range = false)
        waitForIdle()
        f.state.setEditingMode(EditingMode.VI)
        f.state.openItem(item.id)
        waitForIdle()

        onNodeWithTag("edit-body").performClick()
        waitForIdle()
        onNodeWithTag("mode-indicator-body").assertTextEquals("-- NORMAL --")
        onNodeWithTag("edit-body").performKeyInput { pressKey(Key.I) }
        waitForIdle()
        onNodeWithTag("mode-indicator-body").assertTextEquals("-- INSERT --")
        onNodeWithTag("edit-body").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("mode-indicator-body").assertTextEquals("-- NORMAL --")
        onNodeWithTag("mode-indicator-title").assertDoesNotExist()
        f.scope.cancel()
    }

    @Test
    fun viIndicatorShowsVisualModes() = runComposeUiTest {
        val f = Fixture(KeyHandlerFactory::create)
        val p = f.projects.create("Alpha")
        val item = f.items.create(p.id, "title", "one\ntwo")
        setContent { App(f.state) }
        f.state.clickProject(p.id, toggle = false, range = false)
        waitForIdle()
        f.state.setEditingMode(EditingMode.VI)
        f.state.openItem(item.id)
        waitForIdle()

        onNodeWithTag("edit-body").performClick()
        waitForIdle()
        onNodeWithTag("edit-body").performKeyInput { pressKey(Key.V) }
        waitForIdle()
        onNodeWithTag("mode-indicator-body").assertTextEquals("-- VISUAL --")
        onNodeWithTag("edit-body").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("mode-indicator-body").assertTextEquals("-- NORMAL --")
        f.scope.cancel()
    }

    @Test
    fun newItemsOpenInInsertMode() = runComposeUiTest {
        val f = Fixture(KeyHandlerFactory::create)
        val p = f.projects.create("Alpha")
        setContent { App(f.state) }
        f.state.clickProject(p.id, toggle = false, range = false)
        waitForIdle()
        f.state.setEditingMode(EditingMode.VI)
        f.state.newItem(p.id)
        waitForIdle()
        onNodeWithTag("edit-title").performClick()
        waitForIdle()
        onNodeWithTag("mode-indicator-title").assertTextEquals("-- INSERT --")
        f.scope.cancel()
    }
}
