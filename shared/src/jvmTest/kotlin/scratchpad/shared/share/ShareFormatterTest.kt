package scratchpad.shared.share

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShareFormatterTest {
    @Test
    fun encodesSpacesAndNewlines() {
        assertEquals("mailto:?subject=A%20b&body=x%20y%0D%0Az", ShareFormatter.mailtoUri("A b", "x y\nz"))
        assertEquals("mailto:?subject=A&body=x%0D%0Ay", ShareFormatter.mailtoUri("A", "x\r\ny"))
    }

    @Test
    fun encodesReservedCharacters() {
        assertEquals(
            "mailto:?subject=a%26b%23c%3Fd&body=%26%23%3F%3D%2B%25",
            ShareFormatter.mailtoUri("a&b#c?d", "&#?=+%"),
        )
    }

    @Test
    fun encodesUnicodeAsUtf8() {
        assertEquals("mailto:?subject=caf%C3%A9&body=%E2%9C%93%20%F0%9F%98%80", ShareFormatter.mailtoUri("café", "✓ 😀"))
    }

    @Test
    fun subjectIsSingleLine() {
        assertEquals("mailto:?subject=a%20b&body=", ShareFormatter.mailtoUri("a\nb", ""))
    }

    @Test
    fun longBodyIsTruncatedWithNote() {
        val uri = ShareFormatter.mailtoUri("T", "a".repeat(5000))
        val body = uri.substringAfter("&body=")
        assertTrue(body.startsWith("a".repeat(1800)))
        assertTrue(!body.startsWith("a".repeat(1801)))
        assertTrue(body.endsWith("%0D%0A%0D%0A%5B%E2%80%A6truncated%5D"))
    }

    @Test
    fun truncationDoesNotSplitSurrogatePair() {
        val text = "a".repeat(1799) + "😀" + "b".repeat(100)
        val body = ShareFormatter.mailtoUri("T", text).substringAfter("&body=")
        assertTrue(!body.contains("%F0%9F%98%80"))
        assertTrue(!body.contains("%ED"))
    }

    @Test
    fun shortBodyIsNotTruncated() {
        assertTrue(!ShareFormatter.mailtoUri("T", "a".repeat(1800)).contains("truncated"))
    }

    @Test
    fun fileNames() {
        assertEquals("Plan.md", ShareFormatter.markdownFileName("Plan"))
        assertEquals("a b c d.md", ShareFormatter.markdownFileName("a/b\\c:d"))
        assertEquals("Untitled.md", ShareFormatter.markdownFileName(""))
        assertEquals("Untitled.md", ShareFormatter.markdownFileName(" ../ "))
        assertEquals("x y.md", ShareFormatter.markdownFileName("x\n\ty."))
        assertEquals("Café ✓.md", ShareFormatter.markdownFileName("Café ✓"))
        assertEquals(83, ShareFormatter.markdownFileName("z".repeat(200)).length)
    }
}
