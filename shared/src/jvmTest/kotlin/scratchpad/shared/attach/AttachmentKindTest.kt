package scratchpad.shared.attach

import kotlin.test.Test
import kotlin.test.assertEquals

class AttachmentKindTest {
    @Test fun classifiesByExtension() {
        val expected = mapOf(
            "a.png" to AttachmentKind.IMAGE, "a.JPG" to AttachmentKind.IMAGE,
            "a.mp4" to AttachmentKind.VIDEO, "a.mov" to AttachmentKind.VIDEO,
            "a.pdf" to AttachmentKind.PDF, "a.txt" to AttachmentKind.TEXT, "a.md" to AttachmentKind.TEXT,
            "a.mp3" to AttachmentKind.AUDIO, "a.wav" to AttachmentKind.AUDIO,
            "a.zip" to AttachmentKind.ARCHIVE, "a.tar.gz" to AttachmentKind.ARCHIVE,
            "a.xyz" to AttachmentKind.GENERIC, "noext" to AttachmentKind.GENERIC,
        )
        expected.forEach { (n, k) -> assertEquals(k, AttachmentKind.fromFileName(n), n) }
    }

    @Test fun classifiesByMime() {
        assertEquals(AttachmentKind.IMAGE, AttachmentKind.fromMime("image/png"))
        assertEquals(AttachmentKind.PDF, AttachmentKind.fromMime("application/pdf"))
        assertEquals(AttachmentKind.ARCHIVE, AttachmentKind.fromMime("application/zip"))
        assertEquals(AttachmentKind.GENERIC, AttachmentKind.fromMime(null))
        assertEquals(AttachmentKind.TEXT, AttachmentKind.classify("application/octet-stream", "n.md"))
    }

    @Test fun sanitisesWindowsIllegalNames() {
        assertEquals("a_b_c_.txt", FileNames.sanitize("a:b*c?.txt"))
        assertEquals("_CON.txt", FileNames.sanitize("CON.txt"))
        assertEquals("file", FileNames.sanitize("  . "))
    }
}
