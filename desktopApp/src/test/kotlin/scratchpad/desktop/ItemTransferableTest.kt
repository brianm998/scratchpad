package scratchpad.desktop

import scratchpad.desktop.platform.ItemTransferable
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ItemTransferableTest {
    @Test fun flavorsWithoutImage() {
        val f = ItemTransferable.flavorsFor(false)
        assertTrue(DataFlavor.stringFlavor in f)
        assertFalse(DataFlavor.imageFlavor in f)
    }

    @Test fun flavorsWithImage() {
        val f = ItemTransferable.flavorsFor(true)
        assertTrue(DataFlavor.stringFlavor in f)
        assertTrue(DataFlavor.imageFlavor in f)
        assertTrue(ItemTransferable.PNG_FLAVOR in f)
    }

    @Test fun flavorsWithFilesKeepTheOthersAndPutTheFileListLast() {
        val f = ItemTransferable.flavorsFor(true, true)
        assertEquals(listOf(DataFlavor.imageFlavor, ItemTransferable.PNG_FLAVOR, DataFlavor.stringFlavor, DataFlavor.javaFileListFlavor), f)
        // Without an image the file list still comes after the text.
        assertEquals(listOf(DataFlavor.stringFlavor, DataFlavor.javaFileListFlavor), ItemTransferable.flavorsFor(false, true))
        // Without files nothing changes.
        assertEquals(ItemTransferable.flavorsFor(true), ItemTransferable.flavorsFor(true, false))
    }

    @Test fun transferDataHoldsFilesWhenGiven() {
        val out = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(3, 2, BufferedImage.TYPE_INT_ARGB), "png", out)
        val files = listOf(File("/tmp/1-a.png"), File("/tmp/2-b.png"))
        val t = ItemTransferable("hi", out.toByteArray(), files)
        assertTrue(t.isDataFlavorSupported(DataFlavor.javaFileListFlavor))
        assertEquals(files, t.getTransferData(DataFlavor.javaFileListFlavor))
        assertEquals("hi", t.getTransferData(DataFlavor.stringFlavor))
        assertNotNull(t.getTransferData(DataFlavor.imageFlavor))
    }

    @Test fun noFileListFlavorWithoutFiles() {
        val t = ItemTransferable("hi", null)
        assertFalse(t.isDataFlavorSupported(DataFlavor.javaFileListFlavor))
        assertFalse(DataFlavor.javaFileListFlavor in ItemTransferable.flavorsFor(false, false))
    }

    @Test fun transferDataHoldsTextAndImage() {
        val out = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(3, 2, BufferedImage.TYPE_INT_ARGB), "png", out)
        val t = ItemTransferable("hi", out.toByteArray())
        assertEquals("hi", t.getTransferData(DataFlavor.stringFlavor))
        val img = t.getTransferData(DataFlavor.imageFlavor) as BufferedImage
        assertEquals(3, img.width)
        assertEquals(2, img.height)
    }
}
