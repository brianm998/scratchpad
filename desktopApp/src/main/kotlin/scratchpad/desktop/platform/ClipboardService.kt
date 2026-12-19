package scratchpad.desktop.platform

import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

/** Writes text to the system clipboard; faked in tests. */
interface ClipboardService {
    fun setText(text: String)

    /** Current clipboard text, or null when empty or not text. */
    fun getText(): String? = null
}

class AwtClipboardService : ClipboardService {
    override fun setText(text: String) {
        val selection = StringSelection(text)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
    }

    override fun getText(): String? = try {
        Toolkit.getDefaultToolkit().systemClipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as? String
    } catch (_: Exception) {
        null
    }
}
