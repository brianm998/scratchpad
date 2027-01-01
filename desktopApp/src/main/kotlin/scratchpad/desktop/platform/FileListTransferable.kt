package scratchpad.desktop.platform

import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File

/**
 * A [Transferable] that offers [files] to other applications as a file list, the
 * [DataFlavor.javaFileListFlavor] that desktop file managers and editors understand
 * for dragged files. The files are handed over as they are: a drag only ever copies
 * them, so a target can read or duplicate a file but can never move or alter the
 * stored original.
 */
class FileListTransferable(private val files: List<File>) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.javaFileListFlavor)

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean =
        DataFlavor.javaFileListFlavor.equals(flavor)

    override fun getTransferData(flavor: DataFlavor): Any = when {
        DataFlavor.javaFileListFlavor.equals(flavor) -> files
        else -> throw UnsupportedFlavorException(flavor)
    }
}