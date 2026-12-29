package scratchpad.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.semantics.SemanticsActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.desktop.ui.edit.DropFilesKey
import scratchpad.desktop.ui.edit.fileDropTarget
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
class DropTargetTest {
    private val dropNode = SemanticsMatcher.keyIsDefined(DropFilesKey)

    private fun androidx.compose.ui.test.ComposeUiTest.drop(paths: List<String>) {
        val deliver = onNode(dropNode).fetchSemanticsNode().config[DropFilesKey]
        runOnIdle { deliver(paths) }
        waitForIdle()
    }

    @Test
    fun changedCallbackIsTheOneCalled() = runComposeUiTest {
        val calls = mutableListOf<String>()
        var which by mutableStateOf("first")
        setContent {
            val tag = which
            Box(Modifier.fillMaxSize().fileDropTarget { calls += "$tag:${it.single()}" }) { Text("x") }
        }
        waitForIdle()
        drop(listOf("/a"))
        which = "second"
        waitForIdle()
        drop(listOf("/b"))
        assertEquals(listOf("first:/a", "second:/b"), calls)
    }

    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir: File = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val items = ItemRepository(db)
        val store = AttachmentStore(dir, db)
        val project = ProjectRepository(db).create("Alpha")
        val state = AppState(
            ProjectRepository(db), StatusRepository(db), items, FakeClipboard(), scope, attachments = store,
        )
        val a = items.create(project.id)
        val source = File(Files.createTempDirectory("src").toFile(), "a.txt").apply { writeText("x") }.path
    }

    private fun eventually(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 5000
        while (!check() && System.currentTimeMillis() < end) Thread.sleep(25)
        assertTrue(check(), "condition not reached")
    }

    private fun androidx.compose.ui.test.ComposeUiTest.checkDropGoesToNewItem(open: (Fixture) -> Unit) {
        val f = Fixture()
        setContent { App(f.state) }
        f.state.openItem(f.a.id)
        waitForIdle()
        open(f)
        waitForIdle()
        val b = (f.state.screen.value as Screen.ItemEdit).itemId
        assertTrue(b != f.a.id)
        drop(listOf(f.source))
        eventually { f.store.listForItem(b).size == 1 }
        assertEquals(0, f.store.listForItem(f.a.id).size)
        val att = f.store.listForItem(b).single()
        waitUntil(timeoutMillis = 5000) { runCatching { onNodeWithTag("attachment-${att.id}").assertExists() }.isSuccess }
        f.scope.cancel()
    }

    @Test
    fun dropAfterProjectPlusGoesToNewItem() = runComposeUiTest {
        checkDropGoesToNewItem { f -> onNodeWithTag("project-new-item-${f.project.id}").performClick() }
    }

    @Test
    fun dropAfterNewItemShortcutGoesToNewItem() = runComposeUiTest {
        checkDropGoesToNewItem { f -> f.state.newItem(f.project.id) }
    }
}
