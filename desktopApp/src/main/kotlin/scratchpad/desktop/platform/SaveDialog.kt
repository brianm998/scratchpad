package scratchpad.desktop.platform

import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** Asks the user where to save a file; returns null when cancelled. Faked in tests. */
interface SaveDialog {
    fun chooseFile(suggestedName: String): File?
}

class AwtSaveDialog : SaveDialog {
    override fun chooseFile(suggestedName: String): File? {
        val dialog = FileDialog(null as Frame?, "Save as Markdown", FileDialog.SAVE)
        dialog.file = suggestedName
        dialog.isVisible = true
        val name = dialog.file ?: return null
        return File(dialog.directory ?: "", name)
    }
}
