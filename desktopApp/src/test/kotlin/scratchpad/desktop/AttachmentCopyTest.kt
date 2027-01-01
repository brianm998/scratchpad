package scratchpad.desktop

import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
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
import scratchpad.shared.attach.Attachment
import scratchpad.shared.attach.AttachmentStore
import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import scratchpad.shared.repo.StatusRepository
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "Copy" in an attachment's right-click menu: that one file, plus the image for an image. */
@OptIn(ExperimentalTestApi::class)
class AttachmentCopyTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir: File = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val items = ItemRepository(db)
        val projects = ProjectRepository(db)
        val store = AttachmentStore(dir, db)
        val clipboard = FakeClipboard()
        val state = AppState(projects, StatusRepository(db), items, clipboard, scope, attachments = store)
        val item = items.create(projects.create("Alpha").id, "Title")
        val src = Files.createTempDirectory("src").toFile()

        fun attach(name: String, write: (File) -> Unit): Attachment =
            store.add(item.id, File(src, name).also(write).path)

        /** The stored copy of [a], named `<attachment-id>-<name>`. */
        fun stored(a: Attachment): File = store.fileFor(a)
    }

    private fun png(f: File) { ImageIO.write(BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB), "png", f) }

    // ---- the holder, without a window ----

    @Test
    fun imageOffersThatOneFileAndTheImage() {
        val f = Fixture()
        val a = f.attach("screenshot.png", ::png)
        f.state.attachmentCopy.copy(a)
        val stored = f.stored(a)
        assertEquals(listOf(stored), f.clipboard.copiedAttachmentFiles)
        val img = ImageIO.read(assertNotNull(f.clipboard.copiedAttachmentPng).inputStream())
        assertEquals(4, img.width)
        assertEquals(3, img.height)
        // No text at all: the item's own Copy is the one that carries text.
        assertNull(f.clipboard.copied)
        f.scope.cancel()
    }

    @Test
    fun videoOffersThatOneFileAlone() {
        val f = Fixture()
        val a = f.attach("clip.mp4") { it.writeText("not really a video") }
        f.state.attachmentCopy.copy(a)
        assertEquals(listOf(f.stored(a)), f.clipboard.copiedAttachmentFiles)
        assertNull(f.clipboard.copiedAttachmentPng)
        assertNull(f.clipboard.copied)
        f.scope.cancel()
    }

    @Test
    fun otherTypesOfferThatOneFileAlone() {
        val f = Fixture()
        val a = f.attach("notes.txt") { it.writeText("x") }
        f.state.attachmentCopy.copy(a)
        assertEquals(listOf(f.stored(a)), f.clipboard.copiedAttachmentFiles)
        assertNull(f.clipboard.copiedAttachmentPng)
        f.scope.cancel()
    }

    /** An image Java cannot decode (HEIC, SVG, ...) copies as the file alone. */
    @Test
    fun undecodableImageOffersThatOneFileAlone() {
        val f = Fixture()
        val a = f.attach("drawing.png") { it.writeText("not an image") }
        f.state.attachmentCopy.copy(a)
        assertEquals(listOf(f.stored(a)), f.clipboard.copiedAttachmentFiles)
        assertNull(f.clipboard.copiedAttachmentPng)
        f.scope.cancel()
    }

    @Test
    fun missingStoredFileLeavesTheClipboardAlone() {
        val f = Fixture()
        val a = f.attach("screenshot.png", ::png)
        f.stored(a).delete()
        f.state.attachmentCopy.copy(a)
        assertNull(f.clipboard.copiedAttachmentFiles)
        assertNull(f.clipboard.copiedAttachmentPng)
        assertNull(f.clipboard.copied)
        f.scope.cancel()
    }

    // ---- the menu ----

    private fun ComposeUiTest.openMenu(f: Fixture, a: Attachment) {
        setContent { App(f.state) }
        f.state.openItem(f.item.id)
        waitForIdle()
        onNodeWithTag("attachment-${a.id}").performMouseInput { rightClick() }
        waitForIdle()
    }

    private val entries = listOf("Open", "Copy", "Move to note…", "Delete")

    @Test
    fun menuShowsOpenCopyMoveAndDeleteInThatOrder() = runComposeUiTest {
        val f = Fixture()
        val a = f.attach("screenshot.png", ::png)
        openMenu(f, a)
        entries.forEach { onNodeWithText(it).assertExists() }
        val ys = entries.map { onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertTrue(ys.zipWithNext().all { (first, second) -> first < second }, "menu entries are not stacked in order: $ys")
        f.scope.cancel()
    }

    @Test
    fun copyPutsTheStoredFileOnTheClipboard() = runComposeUiTest {
        val f = Fixture()
        val a = f.attach("screenshot.png", ::png)
        openMenu(f, a)
        onNodeWithText("Copy").performClick()
        waitForIdle()
        assertEquals(listOf(f.stored(a)), f.clipboard.copiedAttachmentFiles)
        assertNotNull(f.clipboard.copiedAttachmentPng)
        f.scope.cancel()
    }

    @Test
    fun copyLeavesTheClipboardAloneWhenTheStoredFileIsGone() = runComposeUiTest {
        val f = Fixture()
        val a = f.attach("screenshot.png", ::png)
        openMenu(f, a)
        f.stored(a).delete()
        onNodeWithText("Copy").performClick()
        waitForIdle()
        assertNull(f.clipboard.copiedAttachmentFiles)
        f.scope.cancel()
    }

    /** The item's own Copy button still copies the whole item, text and all. */
    @Test
    fun itemCopyButtonIsUnchanged() = runComposeUiTest {
        val f = Fixture()
        f.attach("screenshot.png", ::png)
        f.state.openItem(f.item.id)
        setContent { App(f.state) }
        waitForIdle()
        onNodeWithTag("edit-copy").performClick()
        waitUntil(timeoutMillis = 5000) { f.clipboard.copied != null }
        assertTrue(f.clipboard.copied!!.startsWith("# Title"))
        // One image attachment: the text, that image as an image flavor and no
        // file list (4692 offers the list only for two or more attachments).
        assertNotNull(f.clipboard.copiedPng)
        assertEquals(emptyList(), f.clipboard.copiedFiles)
        assertNull(f.clipboard.copiedAttachmentFiles)
        f.scope.cancel()
    }
}