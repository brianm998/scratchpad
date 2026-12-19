package scratchpad.desktop.platform

import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

/** Writes text to the system clipboard; faked in tests. */
interface ClipboardService {
    fun setText(text: String)
}

class AwtClipboardService : ClipboardService {
    override fun setText(text: String) {
        val selection = StringSelection(text)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
    }
}
