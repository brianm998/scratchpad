package scratchpad.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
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
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ShiftedKeysUiTest {
    /** Opens a new item holding [title] and [body] in [mode] and hands the state to [block]. */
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
            setContent { App(state) }
            state.clickProject(project.id, toggle = false, range = false)
            waitForIdle()
            state.openItem(item.id)
            waitForIdle()
            block(state)
            scope.cancel()
        }

    private fun ComposeUiTest.press(tag: String, key: Key, shift: Boolean = false) {
        onNodeWithTag(tag).performKeyInput {
            if (shift) withKeyDown(Key.ShiftLeft) { pressKey(key) } else pressKey(key)
        }
        waitForIdle()
    }

    /** Focuses the field, enters vi insert mode when in vi, then selects [from]..[to]. */
    private fun ComposeUiTest.focus(tag: String, mode: EditingMode, from: Int, to: Int = from) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
        if (mode == EditingMode.VI) press(tag, Key.I)
        onNodeWithTag(tag).performTextInputSelection(TextRange(from, to))
        waitForIdle()
    }

    private fun AppState.body() = editSource!!.body.text
    private fun AppState.title() = editSource!!.title.text

    @Test
    fun shiftEnterInsertsANewlineInTheBodyOnly() {
        for (mode in EditingMode.entries) withItem(mode, "Title", "abcdef") { state ->
            focus("edit-body", mode, 1)
            press("edit-body", Key.Enter, shift = true)
            assertEquals("a\nbcdef", state.body(), "mode $mode")
            assertEquals(TextRange(2), state.editSource!!.body.selection, "mode $mode")
            onNodeWithTag("edit-body").performTextInputSelection(TextRange(3, 5))
            press("edit-body", Key.Enter, shift = true)
            assertEquals("a\nb\nef", state.body(), "selection, mode $mode")

            focus("edit-title", mode, 2)
            press("edit-title", Key.Enter, shift = true)
            assertEquals("Title", state.title(), "mode $mode")
            assertEquals("a\nb\nef", state.body(), "mode $mode")
        }
    }

    @Test
    fun shiftBackspaceDeletesLikeBackspace() {
        // A letter, a surrogate pair, a combining accent and a joined emoji.
        val text = "ab\uD83D\uDE00e\u0301\uD83D\uDC69\u200D\uD83D\uDCBB"
        for (mode in EditingMode.entries) for (tag in listOf("edit-title", "edit-body")) {
            fun deletions(shift: Boolean): List<String> {
                val seen = mutableListOf<String>()
                withItem(mode, text, text) { state ->
                    fun now() = if (tag == "edit-title") state.title() else state.body()
                    focus(tag, mode, text.length)
                    repeat(5) { press(tag, Key.Backspace, shift); seen += now() }
                    onNodeWithTag(tag).performTextInputSelection(TextRange(0, now().length))
                    press(tag, Key.Backspace, shift)
                    seen += now()
                }
                return seen
            }
            val plain = deletions(shift = false)
            assertEquals("", plain.last(), "mode $mode $tag")
            assertEquals(plain, deletions(shift = true), "mode $mode $tag")
        }
    }

    @Test
    fun viNormalAndVisualModeKeepTheText() = withItem(EditingMode.VI, "Title", "abc\ndef") { state ->
        for (tag in listOf("edit-title", "edit-body")) {
            onNodeWithTag(tag).performClick()
            waitForIdle()
            for (visual in listOf(false, true)) {
                if (visual) press(tag, Key.V)
                press(tag, Key.Enter, shift = true)
                press(tag, Key.Backspace, shift = true)
                assertEquals("Title", state.title(), "$tag visual=$visual")
                assertEquals("abc\ndef", state.body(), "$tag visual=$visual")
            }
            press(tag, Key.Escape)
        }
    }

    @Test
    fun undoRestoresTheTextAfterShiftEnter() {
        withItem(EditingMode.EMACS, "Title", "abc") { state ->
            focus("edit-body", EditingMode.EMACS, 1)
            press("edit-body", Key.Enter, shift = true)
            assertEquals("a\nbc", state.body())
            onNodeWithTag("edit-body").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Slash) } }
            waitForIdle()
            assertEquals("abc", state.body())
        }
        withItem(EditingMode.VI, "Title", "abc") { state ->
            focus("edit-body", EditingMode.VI, 1)
            press("edit-body", Key.Enter, shift = true)
            assertEquals("a\nbc", state.body())
            press("edit-body", Key.Escape)
            press("edit-body", Key.U)
            assertEquals("abc", state.body())
        }
    }
}
