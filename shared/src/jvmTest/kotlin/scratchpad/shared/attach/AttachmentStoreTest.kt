package scratchpad.shared.attach

import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.model.Clock
import scratchpad.shared.model.RepositoryException
import scratchpad.shared.repo.ItemRepository
import scratchpad.shared.repo.ProjectRepository
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AttachmentStoreTest {
    private val clock = Clock { 5L }

    private fun withStore(block: (File, AttachmentStore, ItemRepository, Long) -> Unit) {
        val tmp = kotlin.io.path.createTempDirectory("sp").toFile()
        try {
            val db = DatabaseFactory.open(File(tmp, "data"))
            val store = AttachmentStore(File(tmp, "data"), db, clock)
            val items = ItemRepository(db, clock, store)
            val item = items.create(ProjectRepository(db, clock).create("P").id)
            block(File(tmp, "src").also { it.mkdirs() }, store, items, item.id)
        } finally { tmp.deleteRecursively() }
    }

    @Test fun addCopiesFileAndRecordsMetadata() = withStore { src, store, _, itemId ->
        val f = File(src, "notes.txt").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val before = f.lastModified()
        val a = store.add(itemId, f.path)
        assertEquals("notes.txt", a.originalName)
        assertEquals(4L, a.sizeBytes)
        assertEquals("text/plain", a.mimeType)
        assertEquals(AttachmentKind.TEXT, a.kind)
        val copy = store.fileFor(a)
        assertNotEquals(f.canonicalPath, copy.canonicalPath)
        assertTrue(copy.path.endsWith("attachments/$itemId/${a.id}-notes.txt"))
        assertContentEquals(byteArrayOf(1, 2, 3, 4), copy.readBytes())
        assertContentEquals(byteArrayOf(1, 2, 3, 4), f.readBytes())
        assertEquals(before, f.lastModified())
        assertEquals(listOf(a), store.listForItem(itemId))
    }

    @Test fun sameNameDoesNotCollide() = withStore { src, store, _, itemId ->
        val f = File(src, "a:b.png").apply { writeText("one") }
        val a1 = store.add(itemId, f.path)
        f.writeText("two!")
        val a2 = store.add(itemId, f.path)
        assertNotEquals(a1.storedPath, a2.storedPath)
        assertEquals("one", store.fileFor(a1).readText())
        assertEquals("two!", store.fileFor(a2).readText())
        assertFalse(a1.storedPath.contains(':'))
    }

    @Test fun failedCopyRollsBackRow() = withStore { src, store, _, itemId ->
        assertFailsWithAny { store.add(itemId, File(src, "missing").path) }
        assertEquals(emptyList(), store.listForItem(itemId))
    }

    @Test fun folderAndMissingFileAreToldApart() = withStore { src, store, _, itemId ->
        val dir = File(src, "adir").apply { mkdirs() }
        kotlin.test.assertFailsWith<RepositoryException.IsFolder> { store.add(itemId, dir.path) }
        kotlin.test.assertFailsWith<RepositoryException.FileMissing> { store.add(itemId, File(src, "gone.txt").path) }
        assertEquals(emptyList(), store.listForItem(itemId))
    }

    @Test fun unreadableFileLeavesNoRowAndNoPartialFile() = withStore { src, store, _, itemId ->
        val f = File(src, "secret.txt").apply { writeText("x") }
        if (!f.setReadable(false)) return@withStore
        try {
            if (f.canRead()) return@withStore // running as root: permissions do not apply
            assertFailsWithAny { store.add(itemId, f.path) }
            assertEquals(emptyList(), store.listForItem(itemId))
            val folder = File(src.parentFile, "data/attachments/$itemId")
            assertEquals(emptyList(), folder.listFiles()?.toList() ?: emptyList())
        } finally { f.setReadable(true) }
    }

    @Test fun deleteRemovesRowAndFile() = withStore { src, store, _, itemId ->
        val a = store.add(itemId, File(src, "x.pdf").apply { writeText("x") }.path)
        val copy = store.fileFor(a)
        store.delete(a.id)
        assertEquals(emptyList(), store.listForItem(itemId))
        assertFalse(copy.exists())
    }

    @Test fun deletingItemRemovesAttachmentsAndFolder() = withStore { src, store, items, itemId ->
        val a = store.add(itemId, File(src, "x.zip").apply { writeText("x") }.path)
        store.add(itemId, File(src, "y.zip").path.let { File(it).apply { writeText("y") }.path })
        val folder = store.fileFor(a).parentFile
        items.delete(itemId)
        assertEquals(emptyList(), store.listForItem(itemId))
        assertFalse(folder.exists())
    }

    private fun assertFailsWithAny(block: () -> Unit) {
        var failed = false
        try { block() } catch (_: Exception) { failed = true }
        assertTrue(failed)
    }
}
