package scratchpad.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import scratchpad.shared.attach.AttachmentStore
import scratchpad.shared.copy.CopyFormatter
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

class CopyImageTest {
    private class Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir: File = Files.createTempDirectory("scratchpad-test").toFile()
        val db = DatabaseFactory.open(dir)
        val items = ItemRepository(db)
        val clipboard = FakeClipboard()
        val state = AppState(
            ProjectRepository(db), StatusRepository(db), items, clipboard, scope,
            attachments = AttachmentStore(dir, db),
        )
        val item = items.create(ProjectRepository(db).create("Alpha").id, "Title", "Body")
        val store = AttachmentStore(dir, db)
        val src: File = Files.createTempDirectory("src").toFile()

        fun attach(name: String, write: (File) -> Unit) {
            val f = File(src, name).also(write)
            store.add(item.id, f.path)
        }
    }

    private fun png(f: File) { ImageIO.write(BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB), "png", f) }

    private fun expectedText(f: Fixture) =
        CopyFormatter.format(
            "Title", "Body", f.items.attachmentNames(f.item.id),
            scratchpad.shared.settings.SettingsRepository.DEFAULT_TRAILING_COMMENT,
        )

    /** The stored file of the attachment [name] of the fixture's item, as an absolute path. */
    private fun storedPath(f: Fixture, name: String): String {
        val a = f.store.listForItem(f.item.id).first { it.originalName == name }
        return f.store.fileFor(a).absolutePath
    }

    @Test fun oneImageCopiesPngAndText() {
        val f = Fixture()
        f.attach("a.png", ::png)
        f.state.copyItem(f.item.id)
        assertEquals(expectedText(f), f.clipboard.copied)
        val img = ImageIO.read(assertNotNull(f.clipboard.copiedPng).inputStream())
        assertEquals(4, img.width)
        assertEquals(3, img.height)
        assertNull(f.state.copyNotice.message.value)
        f.scope.cancel()
    }

    @Test fun secondImageIsListedWithItsPath() {
        val f = Fixture()
        f.attach("a.png", ::png)
        f.attach("b.png", ::png)
        f.state.copyItem(f.item.id)
        assertEquals(
            "# Title\n\nBody\n\nAttachments:\n- a.png\n- b.png (${storedPath(f, "b.png")})\n\n" +
                scratchpad.shared.settings.SettingsRepository.DEFAULT_TRAILING_COMMENT,
            f.clipboard.copied,
        )
        // The first image is still on the clipboard as an image.
        assertNotNull(f.clipboard.copiedPng)
        assertEquals("Copied with 1 of 2 images. The text has the path of the other.", f.state.copyNotice.message.value)
        f.scope.cancel()
    }

    @Test fun noImageCopiesTextOnly() {
        val f = Fixture()
        f.attach("a.txt") { it.writeText("x") }
        f.state.copyItem(f.item.id)
        assertEquals(
            "# Title\n\nBody\n\nAttachments:\n- a.txt (${storedPath(f, "a.txt")})\n\n" +
                scratchpad.shared.settings.SettingsRepository.DEFAULT_TRAILING_COMMENT,
            f.clipboard.copied,
        )
        assertNull(f.clipboard.copiedPng)
        assertNull(f.state.copyNotice.message.value)
        f.scope.cancel()
    }

    @Test fun undecodableImageFallsBackToText() {
        val f = Fixture()
        f.attach("a.png") { it.writeText("not an image") }
        f.state.copyItem(f.item.id)
        assertEquals(
            "# Title\n\nBody\n\nAttachments:\n- a.png (${storedPath(f, "a.png")})\n\n" +
                scratchpad.shared.settings.SettingsRepository.DEFAULT_TRAILING_COMMENT,
            f.clipboard.copied,
        )
        assertNull(f.clipboard.copiedPng)
        assertEquals("Copied with 0 of 1 images. The text has the path of the other.", f.state.copyNotice.message.value)
        f.scope.cancel()
    }
}
