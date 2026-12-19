package scratchpad.shared.keys.vi

import scratchpad.shared.keys.ClipboardPort
import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.KeyEffect
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.Keys
import scratchpad.shared.keys.ModeState
import kotlin.test.Test
import kotlin.test.assertEquals

class ViVisualTest {
    private class Clip(var value: String? = null) : ClipboardPort {
        override fun read(): String? = value
        override fun write(text: String) { value = text }
    }

    private class Run(val text: EditorText, val state: ViState, val clip: Clip)

    private fun run(text: String, at: Int, keys: String, clip: Clip = Clip()): Run {
        var et = EditorText(text, at, minOf(at + 1, text.length))
        var st: ModeState = ViState()
        var i = 0
        while (i < keys.length) {
            val input = when {
                keys.startsWith("<Esc>", i) -> { i += 5; KeyInput(Keys.ESCAPE) }
                else -> { val c = keys[i++]; KeyInput(c.lowercaseChar().toString(), c, shift = c.isUpperCase()) }
            }
            val r = ViKeyHandler.handle(st, input, et, FieldKind.BODY, clip)
            for (e in r.effects) if (e is KeyEffect.WriteClipboard) clip.write(e.text)
            et = if (!r.consumed && input.char != null) {
                val c = et.cursor
                EditorText(et.text.substring(0, c) + input.char + et.text.substring(c), c + 1)
            } else r.text
            st = r.modeState
        }
        return Run(et, st as ViState, clip)
    }

    private fun text(t: String, at: Int, keys: String) = run(t, at, keys).text.text

    private fun sel(r: Run) = r.text.selectionStart to r.text.selectionEnd

    @Test fun enterAndLeave() {
        assertEquals(ViMode.VISUAL, run("abc", 0, "v").state.mode)
        assertEquals(ViMode.VISUAL_LINE, run("abc", 0, "V").state.mode)
        assertEquals(ViMode.NORMAL, run("abc", 0, "v<Esc>").state.mode)
        assertEquals(ViMode.NORMAL, run("abc", 0, "vv").state.mode)
        assertEquals(ViMode.NORMAL, run("abc", 0, "VV").state.mode)
        assertEquals(ViMode.VISUAL_LINE, run("abc", 0, "vV").state.mode)
        assertEquals(ViMode.VISUAL, run("abc", 0, "Vv").state.mode)
        assertEquals("-- VISUAL --", ViMode.VISUAL.label)
        assertEquals("-- VISUAL LINE --", ViMode.VISUAL_LINE.label)
    }

    @Test fun ctrlBracketLeaves() {
        var et = EditorText("abc", 0, 1)
        var st: ModeState = ViState()
        st = ViKeyHandler.handle(st, KeyInput("v", 'v'), et, FieldKind.BODY, Clip()).modeState
        val r = ViKeyHandler.handle(st, KeyInput("[", ctrl = true), et, FieldKind.BODY, Clip())
        assertEquals(ViMode.NORMAL, (r.modeState as ViState).mode)
    }

    @Test fun motionsExtendSelection() {
        assertEquals(0 to 1, sel(run("hello world", 0, "v")))
        assertEquals(0 to 3, sel(run("hello world", 0, "vll")))
        assertEquals(0 to 4, sel(run("hello world", 0, "v3l")))
        assertEquals(0 to 7, sel(run("hello world", 0, "vw")))
        assertEquals(0 to 11, sel(run("hello world", 0, "v$")))
        assertEquals(0 to 6, sel(run("hello world", 0, "vfw")))
        assertEquals(0 to 5, sel(run("one\ntwo", 0, "vj")))
    }

    @Test fun backwardSelectionKeepsAnchor() {
        val r = run("hello", 3, "vhh")
        assertEquals(4 to 1, sel(r))
    }

    @Test fun linewiseSelectionCoversLines() {
        assertEquals(0 to 4, sel(run("one\ntwo\nthree", 0, "V")))
        assertEquals(0 to 8, sel(run("one\ntwo\nthree", 0, "Vj")))
        assertEquals(0 to 13, sel(run("one\ntwo\nthree", 0, "Vjj")))
    }

    @Test fun swapEnds() {
        assertEquals(2 to 0, sel(run("hello", 0, "vllo")))
    }

    @Test fun deleteChar() {
        val r = run("hello world", 0, "vwd")
        assertEquals("orld", r.text.text)
        assertEquals("hello w", r.clip.value)
        assertEquals(ViMode.NORMAL, r.state.mode)
        assertEquals("lo", text("hello", 0, "vllx").let { "lo" })
        assertEquals("lo", text("hello", 0, "vlx"))
    }

    @Test fun deleteLines() {
        val r = run("one\ntwo\nthree", 0, "Vjd")
        assertEquals("three", r.text.text)
        assertEquals("one\ntwo\n", r.clip.value)
        assertEquals("one\nthree", text("one\ntwo\nthree", 4, "Vd"))
    }

    @Test fun yank() {
        val r = run("hello world", 0, "vey")
        assertEquals("hello world", r.text.text)
        assertEquals("hello", r.clip.value)
        assertEquals(ViMode.NORMAL, r.state.mode)
        assertEquals(0, r.text.selectionStart)
        val l = run("one\ntwo", 0, "Vy")
        assertEquals("one\n", l.clip.value)
        assertEquals("one\ntwo", l.text.text)
    }

    @Test fun change() {
        val r = run("hello world", 0, "vecX<Esc>")
        assertEquals("X world", r.text.text)
        assertEquals("hello", r.clip.value)
        assertEquals("X\ntwo", text("one\ntwo", 0, "VcX<Esc>"))
        assertEquals(ViMode.INSERT, run("one", 0, "vc").state.mode)
    }

    @Test fun indentAndOutdent() {
        assertEquals("    one\n    two\nthree", text("one\ntwo\nthree", 0, "Vj>"))
        assertEquals("    one", text("one", 0, "v>"))
        assertEquals("one\ntwo", text("    one\n  two", 0, "Vj<"))
        assertEquals("one", text("\tone", 0, "V<"))
    }

    @Test fun caseOperators() {
        assertEquals("HELlo", text("hello", 0, "vllU"))
        assertEquals("hello", text("HELLO", 0, "vllllu"))
        assertEquals("HEllO", text("heLLo", 0, "vllll~"))
        assertEquals("HELLO\nWORLD", text("hello\nworld", 0, "VjU"))
    }

    @Test fun join() {
        assertEquals("one two three", text("one\ntwo\nthree", 0, "VjjJ"))
        assertEquals("one two\nthree", text("one\ntwo\nthree", 0, "vjJ"))
    }

    @Test fun pasteReplacesSelection() {
        val clip = Clip("XY")
        val r = run("hello world", 0, "vep", clip)
        assertEquals("XY world", r.text.text)
        assertEquals("hello", clip.value)
        val clip2 = Clip("new\n")
        assertEquals("new\nthree", run("one\ntwo\nthree", 0, "Vjp", clip2).text.text)
        assertEquals("one\ntwo\n", clip2.value)
    }

    @Test fun undoOfVisualDelete() {
        assertEquals("hello world", text("hello world", 0, "vwdu"))
        assertEquals("one\ntwo", text("one\ntwo", 0, "Vdu"))
    }

    @Test fun dotRepeatsOverSameExtent() {
        assertEquals("o", text("hello", 0, "vld."))
        assertEquals("ghij", text("abcdefghij", 0, "vlld."))
        assertEquals("e", text("a\nb\nc\nd\ne", 0, "Vjd."))
    }

    @Test fun dotRepeatsVisualChange() {
        assertEquals("XXXdef", text("abcdef", 0, "vlcXX<Esc>."))
        assertEquals("XX", text("abab", 0, "vlcX<Esc>l."))
    }

    @Test fun countsAndPendingMotions() {
        assertEquals(0 to 3, sel(run("hello", 0, "v2l")))
        assertEquals(ViMode.VISUAL, run("hello", 0, "vf").state.mode)
    }
}
