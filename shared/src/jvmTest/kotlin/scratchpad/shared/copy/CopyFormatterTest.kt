package scratchpad.shared.copy

import kotlin.test.Test
import kotlin.test.assertEquals

class CopyFormatterTest {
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
}
