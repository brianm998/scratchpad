package scratchpad.desktop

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

@OptIn(ExperimentalTestApi::class)
class EmacsSearchMemoryUiTest {
    private class Rig(val scope: CoroutineScope, val state: AppState, val first: Long, val second: Long)

    private fun rig(block: ComposeUiTest.(Rig) -> Unit) = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val state = AppState(
            projects, StatusRepository(db), items, FakeClipboard(), scope,
            navRepo = NavStateRepository(db), settingsRepo = SettingsRepository(db), dataDir = dir,
        )
        val p = projects.create("Alpha")
        val a = items.create(p.id, "alpha title", "alpha body text")
        val b = items.create(p.id, "second note", "second body text")
        state.setEditingMode(EditingMode.EMACS)
        setContent { App(state) }
        state.clickProject(p.id, toggle = false, range = false)
        waitForIdle()
        state.openItem(a.id)
        waitForIdle()
        block(Rig(scope, state, a.id, b.id))
        scope.cancel()
    }

    private fun ComposeUiTest.ctrl(tag: String, key: Key) {
        onNodeWithTag(tag).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(key) } }
        waitForIdle()
    }

    private fun ComposeUiTest.alt(tag: String, key: Key) {
        onNodeWithTag(tag).performKeyInput { withKeyDown(Key.AltLeft) { pressKey(key) } }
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

    /** Searches for the typed keys, ending with Enter. */
    private fun ComposeUiTest.search(tag: String, keys: List<Key>) {
        focus(tag)
        ctrl(tag, Key.S)
        for (k in keys) press(tag, k)
        press(tag, Key.Enter)
    }

    @Test
    fun titleSearchIsRepeatedInBody() = rig {
        search("edit-title", listOf(Key.A, Key.L))
        focus("edit-body")
        ctrl("edit-body", Key.S)
        ctrl("edit-body", Key.S)
        onNodeWithTag("isearch-prompt-body").assertTextContains("I-search: al")
    }

    @Test
    fun searchesCarryToAnotherNoteAndMpFindsThem() = rig { r ->
        search("edit-body", listOf(Key.B, Key.O))
        search("edit-body", listOf(Key.T, Key.E))
        r.state.openItem(r.second)
        waitForIdle()
        focus("edit-body")
        ctrl("edit-body", Key.S)
        ctrl("edit-body", Key.S)
        onNodeWithTag("isearch-prompt-body").assertTextContains("I-search: te")
        ctrl("edit-body", Key.G)
        ctrl("edit-body", Key.G)
        ctrl("edit-body", Key.S)
        alt("edit-body", Key.P)
        alt("edit-body", Key.P)
        onNodeWithTag("isearch-prompt-body").assertTextContains("I-search: bo")
    }

    @Test
    fun switchingModeAwayAndBackKeepsThem() = rig { r ->
        search("edit-body", listOf(Key.B, Key.O))
        r.state.setEditingMode(EditingMode.NATIVE)
        waitForIdle()
        r.state.setEditingMode(EditingMode.EMACS)
        waitForIdle()
        focus("edit-body")
        ctrl("edit-body", Key.S)
        ctrl("edit-body", Key.S)
        onNodeWithTag("isearch-prompt-body").assertTextContains("I-search: bo")
    }

    @Test
    fun aNewAppStateStartsWithNone() = rig { r ->
        search("edit-body", listOf(Key.B, Key.O))
        // A fresh AppState builds its own default factory, so it holds no earlier search.
        val fresh = AppState(
            ProjectRepository(DatabaseFactory.open(Files.createTempDirectory("scratchpad-test").toFile())),
            StatusRepository(DatabaseFactory.open(Files.createTempDirectory("scratchpad-test").toFile())),
            ItemRepository(DatabaseFactory.open(Files.createTempDirectory("scratchpad-test").toFile())),
            FakeClipboard(), r.scope,
        )
        val h = fresh.keyHandlerFactory(EditingMode.EMACS)
        val res = h.handle(
            h.initialState(scratchpad.shared.keys.FieldKind.BODY),
            scratchpad.shared.keys.KeyInput("s", null, ctrl = true),
            scratchpad.shared.keys.EditorText("bo", 0), scratchpad.shared.keys.FieldKind.BODY,
            fresh.clipboardPort,
        )
        val h2 = fresh.keyHandlerFactory(EditingMode.EMACS)
        val res2 = h2.handle(
            res.modeState, scratchpad.shared.keys.KeyInput("s", null, ctrl = true),
            res.text, scratchpad.shared.keys.FieldKind.BODY, fresh.clipboardPort,
        )
        kotlin.test.assertEquals("", (res2.modeState as scratchpad.shared.keys.emacs.EmacsState).search!!.string)
    }
}
