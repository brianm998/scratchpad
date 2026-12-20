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

    @Test fun oneImageCopiesPngAndText() {
        val f = Fixture()
        f.attach("a.png", ::png)
        f.state.copyItem(f.item.id)
        assertEquals(expectedText(f), f.clipboard.copied)
        val img = ImageIO.read(assertNotNull(f.clipboard.copiedPng).inputStream())
        assertEquals(4, img.width)
        assertEquals(3, img.height)
        f.scope.cancel()
    }

    @Test fun noImageCopiesTextOnly() {
        val f = Fixture()
        f.attach("a.txt") { it.writeText("x") }
        f.state.copyItem(f.item.id)
        assertEquals(expectedText(f), f.clipboard.copied)
        assertNull(f.clipboard.copiedPng)
        f.scope.cancel()
    }

    @Test fun undecodableImageFallsBackToText() {
        val f = Fixture()
        f.attach("a.png") { it.writeText("not an image") }
        f.state.copyItem(f.item.id)
        assertEquals(expectedText(f), f.clipboard.copied)
        assertNull(f.clipboard.copiedPng)
        f.scope.cancel()
    }
}
