package scratchpad.desktop

import scratchpad.desktop.platform.ClipboardService
import scratchpad.desktop.platform.encodePng
import scratchpad.shared.attach.Attachment
import scratchpad.shared.attach.AttachmentKind
import java.io.File

/**
 * "Copy" in an attachment's right-click menu: that one stored file goes on the
 * clipboard as a file list, and an image Java can decode also goes as the
 * image flavors — with no text, since the file is the copy. A stored file that
 * is gone leaves the clipboard as it was.
 *
 * This is the fallback for apps that paste a list of several files badly; the
 * item's own Copy button keeps copying the whole item (4692).
 */
class AttachmentCopy(
    private val clipboard: ClipboardService,
    private val fileOf: (Attachment) -> File,
) {
    /** Puts the attachment's stored file on the clipboard; does nothing when the file is gone. */
    fun copy(a: Attachment) {
        val file = fileOf(a)
        if (!file.exists()) return
        // Only an image is worth decoding: a video or a text file has no image
        // flavor to offer, and reading its bytes would only waste the click.
        val png = if (a.kind == AttachmentKind.IMAGE) encodePng(file) else null
        clipboard.setFiles(listOf(file), png)
    }
}