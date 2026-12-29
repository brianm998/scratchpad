package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.KeyHandlerFactory
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.Keys
import scratchpad.shared.keys.ModeState
import scratchpad.shared.settings.EditingMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchMemoryTest {
    private class Field(val handler: scratchpad.shared.keys.KeyHandler, val kind: FieldKind, start: String) {
        var text = EditorText(start, 0)
        var state: ModeState = handler.initialState(kind)
        fun key(i: KeyInput) {
            val r = handler.handle(state, i, text, kind, noClip)
            state = r.modeState; text = r.text
        }
        fun type(s: String) = s.forEach { key(KeyInput(it.toString(), it)) }
        fun search(q: String) { key(ctrl("s")); type(q); key(KeyInput(Keys.ENTER)); text = EditorText(text.text, 0) }
        fun prompt() = (state as EmacsState).search!!.string
    }

    private fun emacs(f: (EditingMode) -> scratchpad.shared.keys.KeyHandler) = f(EditingMode.EMACS)

    @Test fun addsNewestFirstWithoutDuplicatesAndCapsAtSixteen() {
        val m = SearchMemory()
        m.add("")
        assertEquals(emptyList(), m.searches)
        assertNull(m.last)
        for (i in 1..20) m.add("q$i")
        m.add("q5")
        assertEquals(16, m.searches.size)
        assertEquals("q5", m.last)
        assertEquals("q20", m.searches[1])
        assertEquals(1, m.searches.count { it == "q5" })
    }

    @Test fun handlersOfOneFactoryShareSearches() {
        val f = KeyHandlerFactory.withSharedSearches()
        val title = Field(emacs(f), FieldKind.TITLE, "alpha beta")
        title.search("beta")
        val body = Field(emacs(f), FieldKind.BODY, "x beta y")
        body.key(ctrl("s")); body.key(ctrl("s"))
        assertEquals("beta", body.prompt())
        body.key(meta("p"))
        assertEquals("beta", body.prompt())
    }

    @Test fun mpFindsEarlierStringsFromAnotherHandler() {
        val f = KeyHandlerFactory.withSharedSearches()
        val a = Field(emacs(f), FieldKind.BODY, "one two three")
        a.search("one"); a.search("two")
        val b = Field(emacs(f), FieldKind.BODY, "one two three")
        b.key(ctrl("s")); b.key(meta("p"))
        assertEquals("two", b.prompt())
        b.key(meta("p"))
        assertEquals("one", b.prompt())
    }

    @Test fun twoFactoriesShareNothing() {
        val a = Field(emacs(KeyHandlerFactory.withSharedSearches()), FieldKind.BODY, "one two")
        a.search("one")
        val b = Field(emacs(KeyHandlerFactory.withSharedSearches()), FieldKind.BODY, "one two")
        b.key(ctrl("s")); b.key(ctrl("s"))
        assertEquals("", b.prompt())
    }

    @Test fun plainCreateAndObjectShareNothing() {
        val a = Field(KeyHandlerFactory.create(EditingMode.EMACS), FieldKind.BODY, "one two")
        a.search("one")
        val b = Field(KeyHandlerFactory.create(EditingMode.EMACS), FieldKind.BODY, "one two")
        b.key(ctrl("s")); b.key(ctrl("s"))
        assertEquals("", b.prompt())
        val r = EmacsKeyHandler.handle(EmacsState(), ctrl("s"), EditorText("one", 0), FieldKind.BODY, noClip)
        assertEquals("", (r.modeState as EmacsState).search!!.string)
    }

    @Test fun repeatingOrCancellingDoesNotRememberUnfinishedSearch() {
        val m = SearchMemory()
        val f = Field(EmacsKeyHandler(m), FieldKind.BODY, "abc")
        f.key(ctrl("s")); f.type("b")
        assertEquals(emptyList(), m.searches)
        f.key(ctrl("g"))
        assertEquals(emptyList(), m.searches)
    }
}
