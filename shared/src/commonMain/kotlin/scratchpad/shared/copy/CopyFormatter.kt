package scratchpad.shared.copy

import scratchpad.shared.attach.Attachment
import scratchpad.shared.attach.AttachmentKind

/** Builds the text the Copy button puts on the clipboard. */
object CopyFormatter {
    /**
     * Format as `# <title>`, a blank line, the body, then (only when there
     * are attachments) a blank line, `Attachments:` and `- <file name>` lines.
     *
     * Line endings are normalised to `\n` and trailing whitespace of the
     * body is removed. An empty title gives `# ` followed by nothing (no
     * placeholder text). A non-blank [trailingComment] is added last, after a blank line, trimmed. An empty body leaves the heading, a blank line and
     * nothing else (with attachments, the list follows that one blank line); the output has no trailing newline.
     */
    fun format(title: String, body: String, attachmentNames: List<String>, trailingComment: String = ""): String {
        val cleanBody = body.replace("\r\n", "\n").replace('\r', '\n').trimEnd()
        val sb = StringBuilder()
        sb.append("# ").append(title.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' '))
        sb.append("\n\n").append(cleanBody)
        if (attachmentNames.isNotEmpty()) {
            if (cleanBody.isNotEmpty()) sb.append("\n\n")
            sb.append("Attachments:")
            for (name in attachmentNames) sb.append("\n- ").append(name)
        }
        val comment = trailingComment.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (comment.isNotEmpty()) sb.append("\n\n").append(comment)
        return sb.toString()
    }

    /**
     * The attachment to offer as the clipboard image: the first image
     * attachment in list order, or null when there is none. An image
     * flavor holds one image, so with several images only this one is
     * chosen; the others go with [files].
     * Whether it can actually go on the clipboard (be decoded) is the
     * caller's to decide; [copyText] then lists whatever did not make it
     * with its full path.
     */
    fun clipboardImage(attachments: List<Attachment>): Attachment? =
        attachments.firstOrNull { it.kind == AttachmentKind.IMAGE }

    /**
     * The attachments Copy offers to the clipboard as a file list, next to
     * the text and the [clipboardImage]: all of them in list order when the
     * item has two or more attachments and at least one is an image, none
     * otherwise ([CopyPayload.files]). The rule does not depend on whether an
     * image can be decoded, so an undecodable one still brings the list.
     */
    fun files(attachments: List<Attachment>): List<Attachment> = CopyPayload.files(attachments)

    /**
     * The Copy text when the clipboard image is [imageOnClipboard] — the
     * [clipboardImage] that could be decoded, or null when no image went
     * on the clipboard: that attachment keeps its name alone, and every
     * other attachment (another image, an image that could not be decoded,
     * a non-image file) is listed with its full path, `- <file name>
     * (<full path>)`, so a reader holding the file can open it. An item
     * whose only image made it to the clipboard therefore copies exactly
     * as [format] with names.
     */
    fun copyText(
        title: String,
        body: String,
        attachments: List<Attachment>,
        imageOnClipboard: Attachment?,
        pathOf: (Attachment) -> String,
        trailingComment: String = "",
    ): String = format(
        title,
        body,
        attachments.map {
            if (it.id == imageOnClipboard?.id) it.originalName
            else "${it.originalName} (${pathOf(it)})"
        },
        trailingComment,
    )
}