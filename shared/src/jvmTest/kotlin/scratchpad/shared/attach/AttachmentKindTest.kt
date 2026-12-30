package scratchpad.shared.attach

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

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

    @Test fun classifiesUnknownTarCompoundNamesByLastExtension() {
        // Only the compound forms the archive table knows are treated as tar.*
        assertEquals("txt", AttachmentKind.extension("backup.tar.txt"))
        assertEquals(AttachmentKind.TEXT, AttachmentKind.fromFileName("backup.tar.txt"))
        assertEquals("pdf", AttachmentKind.extension("notes.tar.pdf"))
        assertEquals(AttachmentKind.PDF, AttachmentKind.fromFileName("notes.tar.pdf"))
        assertEquals("docx", AttachmentKind.extension("x.tar.docx"))
        assertEquals(AttachmentKind.GENERIC, AttachmentKind.fromFileName("x.tar.docx"))
        assertEquals("xyz", AttachmentKind.extension("x.tar.xyz"))
        assertEquals(AttachmentKind.GENERIC, AttachmentKind.fromFileName("x.tar.xyz"))
        assertEquals("txt", AttachmentKind.extension("dir/backup.tar.txt"))
        assertEquals(AttachmentKind.TEXT, AttachmentKind.fromFileName("dir/backup.tar.txt"))
    }

    @Test fun keepsKnownTarCompoundNamesAsArchives() {
        val expected = mapOf(
            "a.tar.gz" to "tar.gz", "a.tar.bz2" to "tar.bz2", "a.tar.xz" to "tar.xz",
            "a.tar" to "tar", "a.tgz" to "tgz",
        )
        expected.forEach { (name, ext) ->
            assertEquals(ext, AttachmentKind.extension(name), name)
            assertEquals(AttachmentKind.ARCHIVE, AttachmentKind.fromFileName(name), name)
        }
    }

    @Test fun classifiesByMime() {
        assertEquals(AttachmentKind.IMAGE, AttachmentKind.fromMime("image/png"))
        assertEquals(AttachmentKind.PDF, AttachmentKind.fromMime("application/pdf"))
        assertEquals(AttachmentKind.ARCHIVE, AttachmentKind.fromMime("application/zip"))
        assertEquals(AttachmentKind.GENERIC, AttachmentKind.fromMime(null))
        assertEquals(AttachmentKind.TEXT, AttachmentKind.classify("application/octet-stream", "n.md"))
    }

    @Test fun everyKnownExtensionHasAMimeThatClassifiesBackToItsKind() {
        val mimeByExtension = AttachmentKind.mimeByExtension
        assertTrue(
            mimeByExtension.keys.all { it in AttachmentKind.knownExtensions },
            "mimeByExtension has keys no extension table knows: ${mimeByExtension.keys - AttachmentKind.knownExtensions}",
        )
        AttachmentKind.knownExtensions.forEach { ext ->
            val mime = assertNotNull(mimeByExtension[ext], "no mime type for .$ext")
            val byExtension = AttachmentKind.fromExtension(ext)
            val byMime = AttachmentKind.fromMime(mime)
            if (byMime == AttachmentKind.GENERIC) {
                // Only an application/* type may lean on classify to settle the kind.
                assertTrue(mime.startsWith("application/"), "$ext -> $mime classifies as GENERIC")
            } else {
                assertEquals(byExtension, byMime, "fromMime($mime) for .$ext")
            }
            assertEquals(byExtension, AttachmentKind.classify(mime, "file.$ext"), "classify($mime) for .$ext")
        }
    }

    @Test fun coversTheExtensionsTheTicketNamed() {
        val expected = mapOf(
            "wmv" to "video/x-ms-wmv", "yaml" to "text/yaml", "yml" to "text/yaml",
            "rtf" to "application/rtf", "aiff" to "audio/aiff",
            "bz2" to "application/x-bzip2", "xz" to "application/x-xz",
            "tar.bz2" to "application/x-bzip2", "tar.xz" to "application/x-xz",
        )
        val kinds = mapOf(
            "wmv" to AttachmentKind.VIDEO, "yaml" to AttachmentKind.TEXT, "yml" to AttachmentKind.TEXT,
            "rtf" to AttachmentKind.TEXT, "aiff" to AttachmentKind.AUDIO,
            "bz2" to AttachmentKind.ARCHIVE, "xz" to AttachmentKind.ARCHIVE,
            "tar.bz2" to AttachmentKind.ARCHIVE, "tar.xz" to AttachmentKind.ARCHIVE,
        )
        expected.forEach { (ext, mime) ->
            assertEquals(mime, AttachmentKind.mimeByExtension[ext], ext)
            assertEquals(kinds.getValue(ext), AttachmentKind.fromExtension(ext), ext)
            assertEquals(kinds.getValue(ext), AttachmentKind.classify(mime, "file.$ext"), ext)
        }
    }

    @Test fun sanitisesWindowsIllegalNames() {
        assertEquals("a_b_c_.txt", FileNames.sanitize("a:b*c?.txt"))
        assertEquals("_CON.txt", FileNames.sanitize("CON.txt"))
        assertEquals("file", FileNames.sanitize("  . "))
        assertEquals("notes.txt", FileNames.sanitize("notes.txt"))
    }

    @Test fun shortenedNamesNeverEndInASpaceOrDot() {
        // A cut can land on a space or a run of dots: the tail is trimmed again.
        val cases = mapOf(
            "a".repeat(119) + " " + "b".repeat(10) to "a".repeat(119),
            // A tail over 10 characters is not an extension, so the cut lands on
            // the run of dots and the stem is trimmed back to the letters.
            "a".repeat(100) + ".".repeat(20) + "b".repeat(15) to "a".repeat(100),
            "a".repeat(115) + " ".repeat(5) + ".pdf" to "a".repeat(115) + ".pdf",
            "a".repeat(100) + ".".repeat(30) + ".pdf" to "a".repeat(100) + ".pdf",
            "n".repeat(200) + ".md" to "n".repeat(117) + ".md",
        )
        cases.forEach { (name, expected) ->
            val result = FileNames.sanitize(name)
            assertEquals(expected, result, name)
            assertTrue(result.isNotBlank(), name)
            assertTrue(result.length <= 120, name)
            assertFalse(result.endsWith(" "), name)
            assertFalse(result.endsWith("."), name)
        }
    }

    @Test fun tinyMaxLengthIsStillSafe() {
        val result = FileNames.sanitize("a very long name .txt", maxLength = 3)
        assertTrue(result.isNotBlank())
        assertTrue(result.length <= 3)
        assertFalse(result.endsWith(" "))
        assertFalse(result.endsWith("."))
    }
}
