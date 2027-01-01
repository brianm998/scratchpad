package scratchpad.desktop.platform

import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO

/**
 * Clipboard contents: the text always, the image (as image and PNG flavors)
 * when [png] is given, and [files] as a file list when it is not empty. The
 * files are handed over as they are, so a target can read or copy them but
 * never move or alter the stored original.
 */
class ItemTransferable(
    private val text: String,
    private val png: ByteArray?,
    private val files: List<File> = emptyList(),
) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> = flavorsFor(png != null, files.isNotEmpty()).toTypedArray()

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavorsFor(png != null, files.isNotEmpty()).any { it.equals(flavor) }

    override fun getTransferData(flavor: DataFlavor): Any = when {
        flavor.equals(DataFlavor.stringFlavor) -> text
        png != null && flavor.equals(DataFlavor.imageFlavor) -> ImageIO.read(ByteArrayInputStream(png))
        png != null && flavor.equals(PNG_FLAVOR) -> ByteArrayInputStream(png)
        files.isNotEmpty() && flavor.equals(DataFlavor.javaFileListFlavor) -> files
        else -> throw UnsupportedFlavorException(flavor)
    }

    companion object {
        val PNG_FLAVOR = DataFlavor("image/png;class=java.io.InputStream", "PNG")

        /** The offered flavors, the file list last: image, PNG, text, files. */
        fun flavorsFor(hasImage: Boolean, hasFiles: Boolean = false): List<DataFlavor> =
            (if (hasImage) listOf(DataFlavor.imageFlavor, PNG_FLAVOR) else emptyList()) +
                DataFlavor.stringFlavor +
                (if (hasFiles) listOf(DataFlavor.javaFileListFlavor) else emptyList())
    }
}