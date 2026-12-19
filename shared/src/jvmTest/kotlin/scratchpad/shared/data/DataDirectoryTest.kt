package scratchpad.shared.data

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DataDirectoryTest {
    @Test fun override() = assertEquals(
        File("/tmp/x"),
        DataDirectory(mapOf("SCRATCHPAD_HOME" to "/tmp/x"), "Mac OS X", "/h").resolve(),
    )

    @Test fun mac() = assertEquals(
        File("/h/Library/Application Support/ScratchPad"),
        DataDirectory(emptyMap(), "Mac OS X", "/h").resolve(),
    )

    @Test fun windows() = assertEquals(
        File("C:/Roam/ScratchPad"),
        DataDirectory(mapOf("APPDATA" to "C:/Roam"), "Windows 11", "C:/u").resolve(),
    )

    @Test fun linuxXdg() = assertEquals(
        File("/xdg/scratchpad"),
        DataDirectory(mapOf("XDG_DATA_HOME" to "/xdg"), "Linux", "/h").resolve(),
    )

    @Test fun linuxDefault() = assertEquals(
        File("/h/.local/share/scratchpad"),
        DataDirectory(emptyMap(), "Linux", "/h").resolve(),
    )

    @Test fun ensureCreatedMakesAttachments() {
        val tmp = kotlin.io.path.createTempDirectory("sp").toFile()
        try {
            val dir = DataDirectory(mapOf("SCRATCHPAD_HOME" to File(tmp, "home").path), "Linux", "/h").ensureCreated()
            assertTrue(File(dir, "attachments").isDirectory)
        } finally {
            tmp.deleteRecursively()
        }
    }
}
