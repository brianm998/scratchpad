package scratchpad.shared.attach

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import scratchpad.shared.db.ScratchPadDatabase
import scratchpad.shared.model.Clock
import scratchpad.shared.model.RepositoryException
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Copies files into `<dataDir>/attachments/<item-id>/<attachment-id>-<name>`; originals are never touched. */
class AttachmentStore(
    private val dataDir: File,
    private val db: ScratchPadDatabase,
    private val clock: Clock = Clock.System,
) : AttachmentFileCleaner {
    private val q get() = db.attachmentQueries
    private val root get() = File(dataDir, "attachments")

    fun add(itemId: Long, sourcePath: String): Attachment {
        val source = File(sourcePath)
        if (source.isDirectory) throw RepositoryException.IsFolder(sourcePath)
        if (!source.isFile) throw RepositoryException.FileMissing(sourcePath)
        if (db.itemQueries.selectItemById(itemId).executeAsOneOrNull() == null) {
            throw RepositoryException.NotFound("item $itemId")
        }
        val name = source.name
        val id = db.transactionWithResult {
            q.insertAttachment(itemId, name, "", detectMime(source), source.length(), clock.nowMillis())
            q.selectLastAttachmentId().executeAsOne()
        }
        val relative = "attachments/$itemId/$id-${FileNames.sanitize(name)}"
        val target = File(dataDir, relative)
        try {
            target.parentFile.mkdirs()
            Files.copy(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            q.updateAttachmentPath(relative, id)
        } catch (e: Throwable) {
            target.delete()
            q.deleteAttachment(id)
            throw e
        }
        return get(id)!!
    }

    fun get(id: Long): Attachment? = q.selectAttachmentById(id, mapper).executeAsOneOrNull()

    fun listForItem(itemId: Long): List<Attachment> =
        q.selectAttachmentsForItem(itemId, mapper).executeAsList()

    fun observeForItem(itemId: Long): Flow<List<Attachment>> =
        q.selectAttachmentsForItem(itemId, mapper).asFlow().mapToList(Dispatchers.Default)

    /** Absolute location of the stored copy. */
    fun fileFor(attachment: Attachment): File = File(dataDir, attachment.storedPath)

    fun delete(attachmentId: Long) {
        val a = get(attachmentId) ?: return
        q.deleteAttachment(attachmentId)
        File(dataDir, a.storedPath).delete()
        a.itemId.let { File(root, it.toString()).delete() } // only succeeds when empty
    }

    /** Removes the item's attachment folder; rows go with the item (cascade). */
    override fun deleteItemFiles(itemId: Long) {
        File(root, itemId.toString()).deleteRecursively()
    }

    private fun detectMime(file: File): String? {
        val probed = try { Files.probeContentType(file.toPath()) } catch (_: Exception) { null }
        if (!probed.isNullOrBlank()) return probed
        return AttachmentKind.mimeByExtension[AttachmentKind.extension(file.name)]
    }

    private val mapper = { id: Long, itemId: Long, name: String, path: String, mime: String?, size: Long, added: Long ->
        Attachment(id, itemId, name, path, mime, size, added)
    }
}
