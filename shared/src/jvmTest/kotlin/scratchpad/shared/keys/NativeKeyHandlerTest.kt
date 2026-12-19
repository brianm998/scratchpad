package scratchpad.shared.keys

import scratchpad.shared.settings.EditingMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NativeKeyHandlerTest {
    private val clip = object : ClipboardPort {
        override fun read(): String? = null
        override fun write(text: String) = error("unused")
    }

    @Test
    fun consumesNothingAndChangesNothing() {
        val text = EditorText("hello", 1, 3)
        val inputs = listOf(
            KeyInput("a", 'a'),
            KeyInput("f", null, ctrl = true),
            KeyInput("f", null, alt = true),
            KeyInput(Keys.ESCAPE),
            KeyInput("[", null, cmd = true),
            KeyInput(Keys.LEFT, null, shift = true),
        )
        for (field in FieldKind.entries) for (i in inputs) {
            val r = NativeKeyHandler.handle(ModeState.None, i, text, field, clip)
            assertFalse(r.consumed)
            assertEquals(text, r.text)
            assertSame(ModeState.None, r.modeState)
            assertTrue(r.effects.isEmpty())
        }
    }

    @Test
    fun factoryReturnsAHandlerForEveryMode() {
        for (m in EditingMode.entries) KeyHandlerFactory.create(m)
        assertSame(NativeKeyHandler, KeyHandlerFactory.create(EditingMode.NATIVE))
    }
}
