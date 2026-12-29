package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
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
class AttachmentAddingTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir: File = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val items = ItemRepository(db)
        val store = AttachmentStore(dir, db)
        val state = AppState(
            ProjectRepository(db), StatusRepository(db), items, FakeClipboard(), scope, attachments = store,
        )
        val item = items.create(ProjectRepository(db).create("Alpha").id)
        val src: File = Files.createTempDirectory("src").toFile()
        val good = File(src, "good.txt").apply { writeText("x") }.path
        val folder = File(src, "stuff").apply { mkdirs() }.path
        val missing = File(src, "gone.txt").path
    }

    private fun eventually(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 5000
        while (!check() && System.currentTimeMillis() < end) Thread.sleep(25)
        assertTrue(check(), "condition not reached")
    }

    @Test
    fun folderFailsAndAddsNothing() {
        val f = Fixture()
        f.state.addAttachments(f.item.id, listOf(f.folder))
        eventually { f.state.attachmentAdding.failures.value.isNotEmpty() }
        assertEquals(
            listOf(AttachmentFailure(f.item.id, "stuff", "folders can't be attached")),
            f.state.attachmentAdding.failures.value,
        )
        assertEquals(emptyList(), f.store.listForItem(f.item.id))
        f.scope.cancel()
    }

    @Test
    fun missingFileFails() {
        val f = Fixture()
        f.state.addAttachments(f.item.id, listOf(f.missing))
        eventually { f.state.attachmentAdding.failures.value.isNotEmpty() }
        assertEquals(
            listOf(AttachmentFailure(f.item.id, "gone.txt", "file not found")),
            f.state.attachmentAdding.failures.value,
        )
        f.scope.cancel()
    }

    @Test
    fun goodFileWithFolderAttachesGoodAndReportsFolderOnly() {
        val f = Fixture()
        f.state.addAttachments(f.item.id, listOf(f.folder, f.good))
        eventually { f.state.attachmentAdding.failures.value.isNotEmpty() && f.store.listForItem(f.item.id).size == 1 }
        assertEquals(listOf("good.txt"), f.store.listForItem(f.item.id).map { it.originalName })
        assertEquals(listOf("stuff"), f.state.attachmentAdding.failures.value.map { it.fileName })
        f.scope.cancel()
    }

    @Test
    fun successfulDropReportsNothing() {
        val f = Fixture()
        f.state.addAttachments(f.item.id, listOf(f.good))
        eventually { f.store.listForItem(f.item.id).size == 1 }
        Thread.sleep(100)
        assertEquals(emptyList(), f.state.attachmentAdding.failures.value)
        f.scope.cancel()
    }

    @Test
    fun severalFailuresMakeOneMessage() {
        val failures = listOf(
            AttachmentFailure(1, "a", "folders can't be attached"),
            AttachmentFailure(1, "b.txt", "file not found"),
        )
        assertEquals(
            "Couldn't attach a: folders can't be attached\nCouldn't attach b.txt: file not found",
            AttachmentAdding.message(failures),
        )
    }

    @Test
    fun editScreenShowsMessageForFolder() = runComposeUiTest {
        val f = Fixture()
        setContent { App(f.state) }
        f.state.openItem(f.item.id)
        waitForIdle()
        f.state.addAttachments(f.item.id, listOf(f.folder))
        waitUntil(timeoutMillis = 5000) {
            runCatching { onNodeWithText("Couldn't attach stuff: folders can't be attached").assertExists() }.isSuccess
        }
        assertEquals(emptyList(), f.state.attachmentAdding.failures.value)
        f.scope.cancel()
    }
}
