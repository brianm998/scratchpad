package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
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
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MoveAttachmentUiTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir: File = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val items = ItemRepository(db)
        val store = AttachmentStore(dir, db)
        val projects = ProjectRepository(db)
        val state = AppState(projects, StatusRepository(db), items, FakeClipboard(), scope, attachments = store)
        val alpha = projects.create("Alpha")
        val beta = projects.create("Beta")
        val item = items.create(alpha.id, "Source")
        val target = items.create(beta.id, "Target note")
        val other = items.create(alpha.id, "Zebra")
        val attachment = store.add(
            item.id, File(Files.createTempDirectory("src").toFile(), "a.txt").apply { writeText("x") }.path,
        )
    }

    private fun eventually(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 5000
        while (!check() && System.currentTimeMillis() < end) Thread.sleep(25)
        assertTrue(check(), "condition not reached")
    }

    private fun androidx.compose.ui.test.ComposeUiTest.openMenu(f: Fixture) {
        setContent { App(f.state) }
        f.state.openItem(f.item.id)
        waitForIdle()
        onNodeWithTag("attachment-${f.attachment.id}").performMouseInput { rightClick() }
        onNodeWithText("Move to note…").performClick()
    }

    @Test
    fun pickMovesAttachmentAndFile() = runComposeUiTest {
        val f = Fixture()
        openMenu(f)
        onNodeWithTag("move-target-${f.target.id}").assertExists()
        onNodeWithTag("move-target-${f.item.id}").assertDoesNotExist()
        onNodeWithTag("move-filter").performTextInput("targ")
        onNodeWithTag("move-target-${f.other.id}").assertDoesNotExist()
        onNodeWithTag("move-target-${f.target.id}").performClick()
        eventually { f.store.get(f.attachment.id)?.itemId == f.target.id }
        assertTrue(f.store.fileFor(f.store.get(f.attachment.id)!!).exists())
        assertEquals(emptyList(), f.store.listForItem(f.item.id))
        f.scope.cancel()
    }

    @Test
    fun cancelChangesNothing() = runComposeUiTest {
        val f = Fixture()
        openMenu(f)
        onNodeWithTag("move-cancel").performClick()
        waitForIdle()
        assertEquals(f.item.id, f.store.get(f.attachment.id)!!.itemId)
        f.scope.cancel()
    }

    @Test
    fun failedMoveShowsError() = runComposeUiTest {
        val f = Fixture()
        openMenu(f)
        f.store.fileFor(f.attachment).delete()
        onNodeWithTag("move-target-${f.target.id}").performClick()
        waitUntil(timeoutMillis = 5000) { f.state.attachmentMove.error.value != null }
        onNodeWithTag("move-error-ok").assertExists()
        assertEquals(f.item.id, f.store.get(f.attachment.id)!!.itemId)
        f.scope.cancel()
    }
}
