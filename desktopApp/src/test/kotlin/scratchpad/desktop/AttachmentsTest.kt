package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.doubleClick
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
import scratchpad.desktop.platform.FileOpener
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
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AttachmentsTest {
    private class FakeOpener : FileOpener {
        val opened = mutableListOf<File>()
        override fun open(file: File) { opened += file }
    }

    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir: File = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val items = ItemRepository(db)
        val store = AttachmentStore(dir, db)
        val opener = FakeOpener()
        val state = AppState(
            ProjectRepository(db), StatusRepository(db), items, FakeClipboard(), scope, attachments = store, fileOpener = opener,
        )
        val item = items.create(ProjectRepository(db).create("Alpha").id)
        val sources = listOf("a.txt", "b.png").map {
            File(Files.createTempDirectory("src").toFile(), it).apply { writeText("x") }.path
        }
    }

    private fun eventually(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 5000
        while (!check() && System.currentTimeMillis() < end) Thread.sleep(25)
        assertTrue(check(), "condition not reached")
    }

    @Test
    fun addedFilesShowIcons() = runComposeUiTest {
        val f = Fixture()
        setContent { App(f.state) }
        f.state.openItem(f.item.id)
        waitForIdle()
        f.state.addAttachments(f.item.id, f.sources)
        eventually { f.store.listForItem(f.item.id).size == 2 }
        waitUntil(timeoutMillis = 5000) { f.store.listForItem(f.item.id).all { runCatching { onNodeWithTag("attachment-${it.id}").assertExists() }.isSuccess } }
        assertEquals(listOf("a.txt", "b.png"), f.store.listForItem(f.item.id).map { it.originalName })
        f.scope.cancel()
    }

    @Test
    fun doubleClickOpensStoredCopy() = runComposeUiTest {
        val f = Fixture()
        val a = f.store.add(f.item.id, f.sources[0])
        setContent { App(f.state) }
        f.state.openItem(f.item.id)
        waitForIdle()
        onNodeWithTag("attachment-${a.id}").performMouseInput { doubleClick() }
        assertEquals(listOf(f.store.fileFor(a)), f.opener.opened)
        f.scope.cancel()
    }

    @Test
    fun deleteAfterConfirmRemovesRecordAndFile() = runComposeUiTest {
        val f = Fixture()
        val a = f.store.add(f.item.id, f.sources[0])
        setContent { App(f.state) }
        f.state.openItem(f.item.id)
        waitForIdle()
        onNodeWithTag("attachment-${a.id}").performMouseInput { rightClick() }
        onNodeWithText("Delete").performClick()
        onNodeWithTag("attachment-delete-confirm").performClick()
        eventually { f.store.get(a.id) == null }
        assertFalse(f.store.fileFor(a).exists())
        f.scope.cancel()
    }
}
