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
     * The text of [format] plus the image to offer as an image flavor: the first
     * image attachment in list order, or null. With several images only the first
     * is chosen; every attachment still appears by name in the text.
     */
    fun payload(title: String, body: String, attachments: List<Attachment>, trailingComment: String = ""): CopyPayload =
        CopyPayload(
            format(title, body, attachments.map { it.originalName }, trailingComment),
            attachments.firstOrNull { it.kind == AttachmentKind.IMAGE },
        )
}
