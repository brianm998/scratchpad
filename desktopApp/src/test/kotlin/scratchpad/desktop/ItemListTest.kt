package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.desktop.platform.ClipboardService
import scratchpad.shared.copy.CopyFormatter
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.model.Priority
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FakeClipboard : ClipboardService {
    var copied: String? = null
    override fun setText(text: String) {
        copied = text
        copiedPng = null
        copiedFiles = emptyList()
    }

    var copiedPng: ByteArray? = null
    var copiedFiles: List<File> = emptyList()
    override fun setItem(text: String, png: ByteArray?, files: List<File>) {
        copied = text
        copiedPng = png
        copiedFiles = files
    }

    /** What an attachment's own "Copy" last put there; null when it never ran. */
    var copiedAttachmentFiles: List<File>? = null
    var copiedAttachmentPng: ByteArray? = null

    override fun setFiles(files: List<File>, png: ByteArray?) {
        copiedAttachmentFiles = files
        copiedAttachmentPng = png
    }

    override fun getText(): String? = copied
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

@OptIn(ExperimentalTestApi::class)
class ItemListTest {
    private class Fixture(val scope: CoroutineScope) {
        val clipboard = FakeClipboard()
        val db = DatabaseFactory.open(Files.createTempDirectory("scratchpad-test").toFile())
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val state = AppState(projects, StatusRepository(db), items, clipboard, scope)
    }

    private fun fixture() = Fixture(CoroutineScope(SupervisorJob() + Dispatchers.Default))

    @Test
    fun deletingOnlyItemShowsEmptyState() = runComposeUiTest {
        val f = fixture()
        val a = f.projects.create("Alpha")
        val only = f.items.create(a.id, "only")
        f.state.clickProject(a.id, toggle = false, range = false)
        setContent { App(f.state) }
        waitUntil(timeoutMillis = 5000) { count("item-row-${only.id}") == 1 }

        f.state.itemDeletion.request(only.id)
        f.state.itemDeletion.confirm()
        waitUntil(timeoutMillis = 5000) { count("empty-no-items") == 1 }
        assertEquals(0, count("item-row-${only.id}"))
        f.scope.cancel()
    }

    @Test
    fun groupsItemsByProjectInPriorityOrder() = runComposeUiTest {
        val f = fixture()
        val a = f.projects.create("Alpha")
        val b = f.projects.create("Beta")
        val low = f.items.create(a.id, "low")
        f.items.update(low.id, "low", "", a.id, low.statusId, Priority.LOW)
        val urgent = f.items.create(a.id, "urgent")
        f.items.update(urgent.id, "urgent", "", a.id, urgent.statusId, Priority.URGENT)
        val other = f.items.create(b.id, "other")
        f.state.clickProject(a.id, toggle = false, range = false)
        f.state.clickProject(b.id, toggle = true, range = false)
        setContent { App(f.state) }
        waitUntil { count("header-${b.id}") == 1 }
        onNodeWithTag("header-${a.id}").assertIsDisplayed()
        onNodeWithTag("header-${b.id}").assertIsDisplayed()
        onNodeWithTag("item-row-${other.id}").assertIsDisplayed()
        val ys = listOf(urgent.id, low.id).map { onNodeWithTag("item-row-$it").fetchSemanticsNode().positionInRoot.y }
        assertTrue(ys[0] < ys[1])
        f.scope.cancel()
    }

    @Test
    fun copyPutsFormattedTextAndShowsCopied() = runComposeUiTest {
        val f = fixture()
        val a = f.projects.create("Alpha")
        val item = f.items.create(a.id, "Title", "Body text")
        f.state.clickProject(a.id, toggle = false, range = false)
        setContent { App(f.state) }
        waitUntil { count("copy-${item.id}") == 1 }
        onNodeWithTag("copy-${item.id}").performClick()
        waitForIdle()
        assertEquals(
            CopyFormatter.format("Title", "Body text", emptyList(), scratchpad.shared.settings.SettingsRepository.DEFAULT_TRAILING_COMMENT),
            f.clipboard.copied,
        )
        onNodeWithText("Copied").assertIsDisplayed()
        f.scope.cancel()
    }

    @Test
    fun completeRemovesRowAndDoneFilterBringsItBack() = runComposeUiTest {
        val f = fixture()
        val a = f.projects.create("Alpha")
        val item = f.items.create(a.id, "Task")
        f.state.clickProject(a.id, toggle = false, range = false)
        setContent { App(f.state) }
        waitUntil { count("complete-${item.id}") == 1 }
        onNodeWithTag("complete-${item.id}").performClick()
        waitUntil { count("item-row-${item.id}") == 0 }
        f.state.toggleStatus(f.state.statuses.value.first { it.name == "done" }.id)
        waitUntil { count("item-row-${item.id}") == 1 }
        f.scope.cancel()
    }

    @Test
    fun emptyStates() = runComposeUiTest {
        val f = fixture()
        val a = f.projects.create("Alpha")
        setContent { App(f.state) }
        onNodeWithTag("empty-no-project").assertIsDisplayed()
        f.state.clickProject(a.id, toggle = false, range = false)
        waitUntil { count("empty-no-items") == 1 }
        f.scope.cancel()
    }

    @Test
    fun copyAppendsProjectOrDefaultTrailingComment() {
        val dir = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val clipboard = FakeClipboard()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val state = AppState(
            projects, StatusRepository(db), items, clipboard, scope,
            settingsRepo = scratchpad.shared.settings.SettingsRepository(db),
        )
        val p = projects.create("P")
        val item = items.create(p.id, "Title")
        val default = scratchpad.shared.settings.SettingsRepository.DEFAULT_TRAILING_COMMENT
        // No comment of its own: the default is appended.
        state.copyItem(item.id)
        assertEquals(CopyFormatter.format("Title", "", emptyList(), default), clipboard.copied)
        state.setDefaultTrailingComment("changed")
        state.copyItem(item.id)
        assertEquals(CopyFormatter.format("Title", "", emptyList(), "changed"), clipboard.copied)
        // Its own comment wins.
        state.setProjectTrailingComment(p.id, "do the thing")
        state.copyItem(item.id)
        assertEquals(CopyFormatter.format("Title", "", emptyList(), "do the thing"), clipboard.copied)
        // Empty means nothing is appended.
        state.setProjectTrailingComment(p.id, "")
        state.copyItem(item.id)
        assertEquals(CopyFormatter.format("Title", "", emptyList()), clipboard.copied)
        // Back to the default.
        state.setProjectTrailingComment(p.id, null)
        state.copyItem(item.id)
        assertEquals(CopyFormatter.format("Title", "", emptyList(), "changed"), clipboard.copied)
        scope.cancel()
    }
}
