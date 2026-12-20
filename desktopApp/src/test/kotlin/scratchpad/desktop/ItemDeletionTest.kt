package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.shared.attach.AttachmentStore
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ItemDeletionTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir: File = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val store = AttachmentStore(dir, db)
        val items = ItemRepository(db, attachmentFiles = store)
        val projects = ProjectRepository(db)
        val project = projects.create("Alpha")
        val state = AppState(
            projects, StatusRepository(db), items, FakeClipboard(), scope, attachments = store,
        )
        val item = items.create(project.id, "Doomed")
        val attachment = store.add(
            item.id,
            File(Files.createTempDirectory("src").toFile(), "a.txt").apply { writeText("x") }.path,
        )
    }

    private fun eventually(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 5000
        while (!check() && System.currentTimeMillis() < end) Thread.sleep(25)
        assertTrue(check(), "condition not reached")
    }

    @Test
    fun requestSetsPendingWithTitleAndAttachmentCount() {
        val f = Fixture()
        f.state.itemDeletion.request(f.item.id)
        assertEquals(PendingItemDeletion(f.item.id, "Doomed", 1), f.state.itemDeletion.pending.value)
        f.scope.cancel()
    }

    @Test
    fun cancelClearsAndDeletesNothing() {
        val f = Fixture()
        f.state.itemDeletion.request(f.item.id)
        f.state.itemDeletion.cancel()
        assertNull(f.state.itemDeletion.pending.value)
        assertNotNull(f.items.get(f.item.id))
        assertTrue(f.store.fileFor(f.attachment).exists())
        f.scope.cancel()
    }

    @Test
    fun confirmDeletesItemAndAttachments() {
        val f = Fixture()
        f.state.itemDeletion.request(f.item.id)
        f.state.itemDeletion.confirm()
        assertNull(f.state.itemDeletion.pending.value)
        eventually { f.items.get(f.item.id) == null }
        assertNull(f.store.get(f.attachment.id))
        eventually { !f.store.fileFor(f.attachment).exists() }
        f.scope.cancel()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.openDialog(f: Fixture) {
        f.state.clickProject(f.project.id, toggle = false, range = false)
        setContent { App(f.state) }
        waitUntil { onAllNodesWithTag("item-row-${f.item.id}").fetchSemanticsNodes().size == 1 }
        onNodeWithTag("item-row-${f.item.id}").performMouseInput { rightClick() }
        onNodeWithText("Delete").performClick()
        onNodeWithText("Delete item?").assertExists()
    }

    @Test
    fun cancelKeepsRow() = runComposeUiTest {
        val f = Fixture()
        openDialog(f)
        onNodeWithTag("item-delete-cancel").performClick()
        waitForIdle()
        onNodeWithTag("item-row-${f.item.id}").assertExists()
        assertNotNull(f.items.get(f.item.id))
        f.scope.cancel()
    }

    @Test
    fun confirmRemovesRowAndFiles() = runComposeUiTest {
        val f = Fixture()
        val file = f.store.fileFor(f.attachment)
        assertTrue(file.exists())
        openDialog(f)
        onNodeWithTag("item-delete-confirm").performClick()
        waitUntil { onAllNodesWithTag("item-row-${f.item.id}").fetchSemanticsNodes().isEmpty() }
        eventually { f.items.get(f.item.id) == null }
        assertFalse(file.exists())
        f.scope.cancel()
    }
}
