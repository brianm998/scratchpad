package scratchpad.desktop

import scratchpad.desktop.platform.ItemTransferable
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
