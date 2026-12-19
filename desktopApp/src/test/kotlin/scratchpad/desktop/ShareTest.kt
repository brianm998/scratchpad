package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.desktop.platform.MailLauncher
import scratchpad.desktop.platform.NativeSharePicker
import scratchpad.desktop.platform.SaveDialog
import scratchpad.desktop.platform.ShareAnchor
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import scratchpad.shared.copy.CopyFormatter
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import scratchpad.shared.share.ShareFormatter
import java.io.File
import java.net.URI
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private class FakeMail : MailLauncher {
    var uri: URI? = null
    override fun mail(uri: URI) { this.uri = uri }
}

private class FakeSave(val target: File?) : SaveDialog {
    var suggested: String? = null
    override fun chooseFile(suggestedName: String): File? { suggested = suggestedName; return target }
}

private class FakePicker : NativeSharePicker {
    var text: String? = null
    var paths: List<String>? = null
    override fun show(text: String, attachmentPaths: List<String>, anchor: ShareAnchor?) {
        this.text = text; paths = attachmentPaths
    }
}

@OptIn(ExperimentalTestApi::class)
class ShareTest {
    private class Fixture(target: File?, val picker: NativeSharePicker? = null) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val mail = FakeMail()
        val save = FakeSave(target)
        val db = DatabaseFactory.open(Files.createTempDirectory("scratchpad-test").toFile())
        val projects = ProjectRepository(db)
        val items = ItemRepository(db)
        val state = AppState(projects, StatusRepository(db), items, FakeClipboard(), scope, mail, save, picker, { listOf("/tmp/a.png") })
        val project = projects.create("Alpha")
        val item = items.create(project.id, "Plan & more").also { items.update(it.id, "Plan & more", "Body é", project.id, it.statusId, it.priority) }
        val text = CopyFormatter.format("Plan & more", "Body é", emptyList())
    }

    private fun tmp() = File(Files.createTempDirectory("scratchpad-share").toFile(), "out.md")

    @Test
    fun listEmailCallsLauncher() = runComposeUiTest {
        val f = Fixture(null)
        setContent { App(f.state) }
        f.state.clickProject(f.project.id, toggle = false, range = false)
        waitForIdle()
        onNodeWithTag("share-${f.item.id}").performClick()
        onNodeWithTag("share-${f.item.id}-email").performClick()
        assertEquals(URI(ShareFormatter.mailtoUri("Plan & more", f.text)), f.mail.uri)
        f.scope.cancel()
    }

    @Test
    fun listSaveWritesMarkdown() = runComposeUiTest {
        val target = tmp()
        val f = Fixture(target)
        setContent { App(f.state) }
        f.state.clickProject(f.project.id, toggle = false, range = false)
        waitForIdle()
        onNodeWithTag("share-${f.item.id}").performClick()
        onNodeWithTag("share-${f.item.id}-save").performClick()
        assertEquals("Plan & more.md", f.save.suggested)
        assertEquals(f.text, target.readText())
        f.scope.cancel()
    }

    @Test
    fun editEmailAndSave() = runComposeUiTest {
        val target = tmp()
        val f = Fixture(target)
        setContent { App(f.state) }
        f.state.openItem(f.item.id)
        waitForIdle()
        onNodeWithTag("edit-share").performClick()
        onNodeWithTag("edit-share-email").performClick()
        assertEquals(URI(ShareFormatter.mailtoUri("Plan & more", f.text)), f.mail.uri)
        onNodeWithTag("edit-share").performClick()
        onNodeWithTag("edit-share-save").performClick()
        assertEquals(f.text, target.readText())
        f.scope.cancel()
    }

    @Test
    fun cancelledSaveWritesNothing() = runComposeUiTest {
        val f = Fixture(null)
        f.state.saveItemAsMarkdown(f.item.id)
        assertNull(f.mail.uri)
        f.scope.cancel()
    }

    @Test
    fun moreEntryAbsentWithoutNativePicker() = runComposeUiTest {
        val f = Fixture(null)
        setContent { App(f.state) }
        f.state.clickProject(f.project.id, toggle = false, range = false)
        waitForIdle()
        onNodeWithTag("share-${f.item.id}").performClick()
        onAllNodesWithTag("share-${f.item.id}-more").assertCountEquals(0)
        f.scope.cancel()
    }

    @Test
    fun moreEntryPassesTextAndAttachments() = runComposeUiTest {
        val picker = FakePicker()
        val f = Fixture(null, picker)
        setContent { App(f.state) }
        f.state.clickProject(f.project.id, toggle = false, range = false)
        waitForIdle()
        onNodeWithTag("share-${f.item.id}").performClick()
        onNodeWithTag("share-${f.item.id}-more").performClick()
        assertEquals(f.text, picker.text)
        assertEquals(listOf("/tmp/a.png"), picker.paths)
        f.scope.cancel()
    }
}
