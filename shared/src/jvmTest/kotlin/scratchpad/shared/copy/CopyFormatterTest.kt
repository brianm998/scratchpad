package scratchpad.shared.copy

import scratchpad.shared.attach.Attachment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CopyFormatterTest {
    private fun att(id: Long, name: String, mime: String?) = Attachment(id, 1, name, "/x/$name", mime, 1, 0)
    @Test
    fun titleAndBody() {
        assertEquals("# T\n\nhello", CopyFormatter.format("T", "hello", emptyList()))
    }

    @Test
    fun withTwoAttachments() {
        assertEquals(
            "# T\n\nhello\n\nAttachments:\n- a.pdf\n- b.png",
            CopyFormatter.format("T", "hello", listOf("a.pdf", "b.png")),
        )
    }

    @Test
    fun emptyBody() {
        assertEquals("# T\n\n", CopyFormatter.format("T", "", emptyList()))
        assertEquals("# T\n\nAttachments:\n- a", CopyFormatter.format("T", "", listOf("a")))
    }

    @Test
    fun trailingNewlinesTrimmed() {
        assertEquals(
            "# T\n\nhi\n\nAttachments:\n- a",
            CopyFormatter.format("T", "hi\n\n\n  \n", listOf("a")),
        )
    }

    @Test
    fun crlfNormalised() {
        assertEquals("# T\n\na\nb\n\nc", CopyFormatter.format("T", "a\r\nb\r\n\r\nc\r\n", emptyList()))
    }

    @Test
    fun emptyTitle() {
        assertEquals("# \n\nx", CopyFormatter.format("", "x", emptyList()))
    }

    @Test
    fun trailingCommentIsAppendedAfterBlankLine() {
        assertEquals(
            "# T\n\nbody\n\nAttachments:\n- a.png\n\nplan it",
            CopyFormatter.format("T", "body", listOf("a.png"), "  plan it\n"),
        )
        assertEquals("# T\n\nbody\n\nplan it", CopyFormatter.format("T", "body", emptyList(), "plan it"))
        assertEquals("# T\n\n\n\nplan it", CopyFormatter.format("T", "", emptyList(), "plan it"))
    }

    @Test
    fun blankTrailingCommentAddsNothing() {
        assertEquals(CopyFormatter.format("T", "body", emptyList()), CopyFormatter.format("T", "body", emptyList(), " \n "))
    }

    @Test
    fun clipboardImagePicksFirstImageOrNone() {
        assertNull(CopyFormatter.clipboardImage(emptyList()))
        assertNull(CopyFormatter.clipboardImage(listOf(att(1, "a.pdf", "application/pdf"))))
        val l = listOf(att(1, "a.png", "image/png"), att(2, "b.jpg", "image/jpeg"))
        assertEquals(l[0], CopyFormatter.clipboardImage(l))
    }

    @Test
    fun filesOfferedOnlyWithSeveralAttachmentsAndAnImage() {
        assertEquals(emptyList(), CopyFormatter.files(emptyList()))
        // One attachment: the old behaviour, the image alone.
        assertEquals(emptyList(), CopyFormatter.files(listOf(att(1, "a.png", "image/png"))))
        assertEquals(emptyList(), CopyFormatter.files(listOf(att(1, "a.pdf", "application/pdf"))))
        // Several attachments, no image among them: nothing extra either.
        val noImage = listOf(att(1, "a.pdf", "application/pdf"), att(2, "b.txt", "text/plain"))
        assertEquals(emptyList(), CopyFormatter.files(noImage))
        // Two or more attachments with an image: every one, in list order.
        val two = listOf(att(1, "a.png", "image/png"), att(2, "b.png", "image/png"))
        assertEquals(two, CopyFormatter.files(two))
        val mixed = listOf(att(1, "a.mp4", "video/mp4"), att(2, "b.png", "image/png"), att(3, "c.pdf", "application/pdf"))
        assertEquals(mixed, CopyFormatter.files(mixed))
    }

    @Test
    fun filesDoNotDependOnTheOrderOfTheImage() {
        val l = listOf(att(1, "a.pdf", "application/pdf"), att(2, "b.png", "image/png"))
        assertEquals(l, CopyFormatter.files(l))
    }

    @Test
    fun copyTextKeepsClipboardImageByNameAndOthersGetPath() {
        val l = listOf(att(1, "a.png", "image/png"), att(2, "b.png", "image/png"))
        assertEquals(
            "# T\n\nB\n\nAttachments:\n- a.png\n- b.png (/x/b.png)",
            CopyFormatter.copyText("T", "B", l, l[0], { it.storedPath }),
        )
    }

    @Test
    fun copyTextWithoutClipboardImageListsEveryPath() {
        val l = listOf(att(1, "a.pdf", "application/pdf"), att(2, "b.png", "image/png"))
        assertEquals(
            "# T\n\nB\n\nAttachments:\n- a.pdf (/x/a.pdf)\n- b.png (/x/b.png)",
            CopyFormatter.copyText("T", "B", l, null, { it.storedPath }),
        )
    }

    @Test
    fun copyTextWithOneImageOnClipboardIsNamesOnly() {
        val l = listOf(att(1, "a.png", "image/png"))
        assertEquals(
            CopyFormatter.format("T", "B", listOf("a.png")),
            CopyFormatter.copyText("T", "B", l, l[0], { it.storedPath }),
        )
    }
}
