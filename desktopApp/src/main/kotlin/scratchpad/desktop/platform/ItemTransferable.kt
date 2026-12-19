package scratchpad.desktop.platform

import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO

/** Clipboard contents: the text always, and the image (as image and PNG flavors) when [png] is given. */
class ItemTransferable(private val text: String, private val png: ByteArray?) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> = flavorsFor(png != null).toTypedArray()

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavorsFor(png != null).any { it.equals(flavor) }

    override fun getTransferData(flavor: DataFlavor): Any = when {
        flavor.equals(DataFlavor.stringFlavor) -> text
        png != null && flavor.equals(DataFlavor.imageFlavor) -> ImageIO.read(ByteArrayInputStream(png))
        png != null && flavor.equals(PNG_FLAVOR) -> ByteArrayInputStream(png)
        else -> throw UnsupportedFlavorException(flavor)
    }

    companion object {
        val PNG_FLAVOR = DataFlavor("image/png;class=java.io.InputStream", "PNG")

        fun flavorsFor(hasImage: Boolean): List<DataFlavor> =
            if (hasImage) listOf(DataFlavor.imageFlavor, PNG_FLAVOR, DataFlavor.stringFlavor)
            else listOf(DataFlavor.stringFlavor)
    }
}
