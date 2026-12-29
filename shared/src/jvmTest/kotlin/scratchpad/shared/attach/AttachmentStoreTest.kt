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
        assertTrue(copy.invariantSeparatorsPath.endsWith("attachments/$itemId/${a.id}-notes.txt"))
        assertContentEquals(byteArrayOf(1, 2, 3, 4), copy.readBytes())
        assertContentEquals(byteArrayOf(1, 2, 3, 4), f.readBytes())
        assertEquals(before, f.lastModified())
        assertEquals(listOf(a), store.listForItem(itemId))
    }

    @Test fun sameNameDoesNotCollide() = withStore { src, store, _, itemId ->
        val f = File(src, "image.png").apply { writeText("one") }
        val a1 = store.add(itemId, f.path)
        f.writeText("two!")
        val a2 = store.add(itemId, f.path)
        assertNotEquals(a1.storedPath, a2.storedPath)
        assertEquals("one", store.fileFor(a1).readText())
        assertEquals("two!", store.fileFor(a2).readText())
    }

    @Test fun addSanitisesColonInStoredPath() = withStore { src, store, _, itemId ->
        if (File.separatorChar == '\\') return@withStore // Windows forbids colons in file names.
        val f = File(src, "a:b.png").apply { writeText("one") }
        val attachment = store.add(itemId, f.path)
        assertEquals("a:b.png", attachment.originalName)
        assertFalse(attachment.storedPath.contains(':'))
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

    @Test fun moveRelocatesRecordAndFile() = withStore { src, store, items, itemId ->
        val other = items.create(items.get(itemId)!!.projectId).id
        val a = store.add(itemId, File(src, "m.txt").apply { writeText("hi") }.path)
        val oldFolder = store.fileFor(a).parentFile
        store.move(a.id, other)
        val moved = store.get(a.id)!!
        assertEquals(other, moved.itemId)
        assertTrue(moved.storedPath.endsWith("attachments/$other/${a.id}-m.txt"))
        assertEquals("hi", store.fileFor(moved).readText())
        assertFalse(store.fileFor(a).exists())
        assertFalse(oldFolder.exists())
        assertEquals(emptyList(), store.listForItem(itemId))
    }

    @Test fun moveToSameItemDoesNothingAndMissingThrows() = withStore { src, store, _, itemId ->
        val a = store.add(itemId, File(src, "m.txt").apply { writeText("hi") }.path)
        store.move(a.id, itemId)
        assertEquals(a, store.get(a.id))
        assertTrue(store.fileFor(a).exists())
        assertFailsWithAny { store.move(a.id, 9999) }
        assertFailsWithAny { store.move(9999, itemId) }
    }

    @Test fun failedMoveLeavesEverythingAsItWas() = withStore { src, store, items, itemId ->
        val other = items.create(items.get(itemId)!!.projectId).id
        val a = store.add(itemId, File(src, "m.txt").apply { writeText("hi") }.path)
        store.fileFor(a).delete() // copy will fail
        assertFailsWithAny { store.move(a.id, other) }
        assertEquals(a, store.get(a.id))
        assertFalse(File(store.fileFor(a).parentFile.parentFile, other.toString()).exists())
    }

    private fun assertFailsWithAny(block: () -> Unit) {
        var failed = false
        try { block() } catch (_: Exception) { failed = true }
        assertTrue(failed)
    }
}
