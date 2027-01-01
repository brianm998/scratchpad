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
        assertEquals(emptyList(), f.clipboard.copiedFiles)
        f.scope.cancel()
    }

    /** The stored file of the attachment [name], as an absolute path. */
    private fun storedFiles(f: Fixture, vararg names: String): List<File> = names.map { storedPath(f, it).let(::File) }

    @Test fun twoImagesOfferTheTextTheImageAndBothFiles() {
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
        // Both stored files go as a file list, in attachment order, under their stored names.
        assertEquals(storedFiles(f, "a.png", "b.png").map { it.name }, f.clipboard.copiedFiles.map { it.name })
        assertEquals(storedFiles(f, "a.png", "b.png"), f.clipboard.copiedFiles)
        f.scope.cancel()
    }

    @Test fun imageAndVideoOfferBothFiles() {
        val f = Fixture()
        f.attach("a.png", ::png)
        f.attach("b.mp4") { it.writeText("not really a video") }
        f.state.copyItem(f.item.id)
        assertEquals(storedFiles(f, "a.png", "b.mp4"), f.clipboard.copiedFiles)
        assertEquals("# Title\n\nBody\n\nAttachments:\n- a.png\n- b.mp4 (${storedPath(f, "b.mp4")})\n\n" +
            scratchpad.shared.settings.SettingsRepository.DEFAULT_TRAILING_COMMENT, f.clipboard.copied)
        f.scope.cancel()
    }

    @Test fun oneAttachmentOffersNoFileList() {
        val f = Fixture()
        f.attach("a.png", ::png)
        f.state.copyItem(f.item.id)
        assertEquals(emptyList(), f.clipboard.copiedFiles)
        assertNotNull(f.clipboard.copiedPng)
        f.scope.cancel()
    }

    @Test fun severalNonImageAttachmentsOfferNoFileList() {
        val f = Fixture()
        f.attach("a.txt") { it.writeText("x") }
        f.attach("b.pdf") { it.writeText("%PDF-1.4") }
        f.state.copyItem(f.item.id)
        assertEquals(
            "# Title\n\nBody\n\nAttachments:\n- a.txt (${storedPath(f, "a.txt")})\n- b.pdf (${storedPath(f, "b.pdf")})\n\n" +
                scratchpad.shared.settings.SettingsRepository.DEFAULT_TRAILING_COMMENT,
            f.clipboard.copied,
        )
        assertNull(f.clipboard.copiedPng)
        assertEquals(emptyList(), f.clipboard.copiedFiles)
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
        f.scope.cancel()
    }

    @Test fun undecodableImageAmongSeveralStillOffersTheFiles() {
        val f = Fixture()
        f.attach("a.png") { it.writeText("not an image") }
        f.attach("b.png", ::png)
        f.state.copyItem(f.item.id)
        assertNull(f.clipboard.copiedPng)
        assertEquals(storedFiles(f, "a.png", "b.png"), f.clipboard.copiedFiles)
        f.scope.cancel()
    }

    @Test fun missingStoredFileIsLeftOut() {
        val f = Fixture()
        f.attach("a.png", ::png)
        f.attach("b.png", ::png)
        f.store.fileFor(f.store.listForItem(f.item.id).first { it.originalName == "b.png" }).delete()
        f.state.copyItem(f.item.id)
        assertEquals(storedFiles(f, "a.png"), f.clipboard.copiedFiles)
        f.scope.cancel()
    }
}
