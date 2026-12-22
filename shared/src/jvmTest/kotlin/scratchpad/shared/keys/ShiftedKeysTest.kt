package scratchpad.shared.keys

import kotlin.test.*

class ShiftedKeysTest {
    private val enter = KeyInput(Keys.ENTER, shift = true)
    private val backspace = KeyInput(Keys.BACKSPACE, shift = true)

    private fun apply(input: KeyInput, text: String, from: Int, to: Int = from, field: FieldKind = FieldKind.BODY) =
        shiftedKeyEdit(input, EditorText(text, from, to), field)

    private fun check(r: EditorText?, text: String, cursor: Int) {
        assertNotNull(r)
        assertEquals(text, r.text)
        assertEquals(cursor, r.selectionStart)
        assertEquals(cursor, r.selectionEnd)
    }

    @Test fun shiftEnterInsertsNewline() = check(apply(enter, "abc", 1), "a\nbc", 2)
    @Test fun shiftEnterReplacesSelection() = check(apply(enter, "abcd", 3, 1), "a\nd", 2)
    @Test fun shiftEnterInTitleDoesNothing() = assertNull(apply(enter, "abc", 1, field = FieldKind.TITLE))

    @Test fun shiftBackspaceDeletesInBothFields() {
        for (field in FieldKind.entries) check(apply(backspace, "abc", 2, field = field), "ac", 1)
    }
    @Test fun shiftBackspaceDeletesSelection() = check(apply(backspace, "abcd", 1, 3), "ad", 1)
    @Test fun shiftBackspaceAtStartDoesNothing() = assertNull(apply(backspace, "abc", 0))
    @Test fun shiftBackspaceKeepsSurrogatePairsWhole() = check(apply(backspace, "a\uD83D\uDE00b", 3), "ab", 1)
    @Test fun shiftBackspaceUsesPreviousBreak() {
        val r = shiftedKeyEdit(backspace, EditorText("ae\u0301", 3), FieldKind.BODY) { _, _ -> 1 }
        check(r, "a", 1)
    }

    @Test fun plainAndModifiedKeysAreLeftAlone() {
        for (key in listOf(Keys.ENTER, Keys.BACKSPACE)) {
            for (input in listOf(
                KeyInput(key),
                KeyInput(key, shift = true, ctrl = true),
                KeyInput(key, shift = true, alt = true),
                KeyInput(key, shift = true, cmd = true),
            )) assertNull(apply(input, "abc", 2), "$input")
        }
        assertNull(apply(KeyInput("a", 'A', shift = true), "abc", 2))
    }
}
