package scratchpad.shared.attach

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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
        if (!source.isFile) throw RepositoryException.NotFound("file $sourcePath")
        if (db.itemQueries.selectItemById(itemId).executeAsOneOrNull() == null) {
            throw RepositoryException.NotFound("item $itemId")
        }
        val name = source.name
        val id = db.transactionWithResult {
            q.insertAttachment(itemId, name, "", detectMime(source), source.length(), clock.nowMillis())
            q.lastInsertRowId().executeAsOne()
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

    fun get(id: Long): Attachment? = q.selectAttachmentById(id).executeAsOneOrNull()?.toModel()

    fun listForItem(itemId: Long): List<Attachment> =
        q.selectAttachmentsForItem(itemId).executeAsList().map { it.toModel() }

    fun observeForItem(itemId: Long): Flow<List<Attachment>> =
        q.selectAttachmentsForItem(itemId).asFlow().mapToList(Dispatchers.Default).map { rows -> rows.map { it.toModel() } }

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

    private fun scratchpad.shared.db.Attachment.toModel() =
        Attachment(id, item_id, original_name, stored_path, mime_type, size_bytes, added_at)
}
