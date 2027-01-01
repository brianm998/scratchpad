package scratchpad.desktop.platform

import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File

/** Writes text to the system clipboard; faked in tests. */
interface ClipboardService {
    fun setText(text: String)

    /**
     * Text plus, when [png] is given, that image as an image flavor, plus
     * [files] as a file list when it is not empty.
     */
    fun setItem(text: String, png: ByteArray?, files: List<File> = emptyList()) = setText(text)

    /** Current clipboard text, or null when empty or not text. */
    fun getText(): String? = null
}

class AwtClipboardService : ClipboardService {
    override fun setText(text: String) {
        val selection = StringSelection(text)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
    }

    override fun setItem(text: String, png: ByteArray?, files: List<File>) {
        val t = ItemTransferable(text, png, files)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(t, null)
    }

    override fun getText(): String? = try {
        Toolkit.getDefaultToolkit().systemClipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as? String
    } catch (_: Exception) {
        null
    }
}