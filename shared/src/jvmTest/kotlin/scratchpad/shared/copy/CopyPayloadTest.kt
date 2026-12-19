package scratchpad.shared.copy

import scratchpad.shared.attach.Attachment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CopyPayloadTest {
    private fun att(id: Long, name: String, mime: String?) = Attachment(id, 1, name, "/x/$name", mime, 1, 0)
    private fun names(l: List<Attachment>) = l.map { it.originalName }

    @Test fun noAttachmentsNoImage() {
        val p = CopyFormatter.payload("T", "B", emptyList())
        assertNull(p.image)
        assertEquals(CopyFormatter.format("T", "B", emptyList()), p.text)
    }

    @Test fun nonImageOnlyGivesNoImage() {
        val l = listOf(att(1, "a.pdf", "application/pdf"))
        assertNull(CopyFormatter.payload("T", "B", l).image)
    }

    @Test fun oneImageWithPdf() {
        val l = listOf(att(1, "a.pdf", "application/pdf"), att(2, "b.png", "image/png"))
        val p = CopyFormatter.payload("T", "B", l)
        assertEquals(l[1], p.image)
        assertEquals(CopyFormatter.format("T", "B", names(l)), p.text)
    }

    @Test fun severalImagesPickFirst() {
        val l = listOf(att(1, "a.png", "image/png"), att(2, "b.jpg", "image/jpeg"))
        val p = CopyFormatter.payload("T", "B", l)
        assertEquals(l[0], p.image)
        assertEquals(CopyFormatter.format("T", "B", listOf("a.png", "b.jpg")), p.text)
    }
}
