package scratchpad.shared.copy

import scratchpad.shared.attach.Attachment
import scratchpad.shared.attach.AttachmentKind

/**
 * Which of an item's attachments go on the clipboard besides the copy text.
 * Pure logic, so the rule is unit-tested without a clipboard.
 */
object CopyPayload {
    /**
     * Every attachment, in list order, when the item has two or more
     * attachments and at least one of them is an image; otherwise none.
     *
     * An item whose attachments are all files of one kind, or a single
     * attachment, copies as before: the text, plus the first image when there
     * is one. Once an item holds several attachments and one is an image, a
     * clipboard file list can carry all of them, so nothing is left behind.
     * Whether a stored file is still there is the caller's to check.
     */
    fun files(attachments: List<Attachment>): List<Attachment> =
        if (attachments.size >= 2 && attachments.any { it.kind == AttachmentKind.IMAGE }) attachments else emptyList()
}