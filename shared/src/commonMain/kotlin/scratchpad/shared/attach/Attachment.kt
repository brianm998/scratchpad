package scratchpad.shared.attach

data class Attachment(
    val id: Long,
    val itemId: Long,
    val originalName: String,
    val storedPath: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val addedAt: Long,
) {
    val kind: AttachmentKind get() = AttachmentKind.classify(mimeType, originalName)
}

/** Removes the stored files of items; called by the item repository when an item is deleted. */
fun interface AttachmentFileCleaner {
    fun deleteItemFiles(itemId: Long)

    companion object {
        val None = AttachmentFileCleaner { }
    }
}
