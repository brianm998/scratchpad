package scratchpad.desktop

import scratchpad.desktop.platform.FileListTransferable
import java.awt.datatransfer.DataFlavor
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FileListTransferableTest {
    @Test
    fun offersOnlyTheFileListFlavor() {
        val t = FileListTransferable(listOf(File("/tmp/a.png")))
        val flavors = t.getTransferDataFlavors().toList()
        assertEquals(listOf(DataFlavor.javaFileListFlavor), flavors)
        assertTrue(t.isDataFlavorSupported(DataFlavor.javaFileListFlavor))
        assertFalse(t.isDataFlavorSupported(DataFlavor.stringFlavor))
    }

    @Test
    fun contentsAreTheGivenFiles() {
        val files = listOf(File("/tmp/a.png"), File("/tmp/b.mp4"))
        val t = FileListTransferable(files)
        @Suppress("UNCHECKED_CAST")
        val got = t.getTransferData(DataFlavor.javaFileListFlavor) as List<File>
        assertEquals(files, got)
    }

    @Test
    fun otherFlavorsAreUnsupported() {
        val t = FileListTransferable(listOf(File("/tmp/a.png")))
        assertFails { t.getTransferData(DataFlavor.stringFlavor) }
    }
}