package scratchpad.desktop.platform

import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/** Writes text to the system clipboard; faked in tests. */
interface ClipboardService {
    fun setText(text: String)

    /**
     * Text plus, when [png] is given, that image as an image flavor, plus
     * [files] as a file list when it is not empty.
     */
    fun setItem(text: String, png: ByteArray?, files: List<File> = emptyList()) = setText(text)

    /**
     * What an attachment's own "Copy" puts there: [files] as a file list and,
     * when [png] is given, that image as the image flavors too, and no text
     * flavor at all. The default carries as much of it as [setItem] can, with
     * an empty text in place of the text that is left out.
     */
    fun setFiles(files: List<File>, png: ByteArray?) = setItem("", png, files)

    /** Current clipboard text, or null when empty or not text. */
    fun getText(): String? = null
}

class AwtClipboardService : ClipboardService {
    override fun setText(text: String) {
        val selection = StringSelection(text)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
    }

    override fun setItem(text: String, png: ByteArray?, files: List<File>) = setContents(ItemTransferable(text, png, files))

    override fun setFiles(files: List<File>, png: ByteArray?) = setContents(ItemTransferable(null, png, files))

    private fun setContents(t: Transferable) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(t, null)
    }

    override fun getText(): String? = try {
        Toolkit.getDefaultToolkit().systemClipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as? String
    } catch (_: Exception) {
        null
    }
}

/**
 * PNG bytes of the image file, or null when it cannot be read or decoded
 * (HEIC, SVG, a video, ...). Only the clipboard needs it: a target takes the
 * image either as a [java.awt.Image] or as PNG data, and both come from the
 * bytes. [AppState.copyItem] and an attachment's "Copy" share this.
 */
fun encodePng(file: File): ByteArray? = try {
    val img = ImageIO.read(file)
    if (img == null) null else ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
} catch (_: Exception) {
    null
}
