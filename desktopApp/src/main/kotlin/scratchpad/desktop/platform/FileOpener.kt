package scratchpad.desktop.platform

import java.awt.Desktop
import java.io.File

/** Opens a file with the system's default application; faked in tests. */
interface FileOpener {
    fun open(file: File)
}

class DesktopFileOpener : FileOpener {
    override fun open(file: File) {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            Desktop.getDesktop().open(file)
        }
    }
}

object NoOpFileOpener : FileOpener {
    override fun open(file: File) = Unit
}
