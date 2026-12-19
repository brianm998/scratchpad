package scratchpad.shared.keys.vi

import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.ModeState
import scratchpad.shared.keys.UndoStack

enum class ViMode(val label: String) {
    NORMAL("-- NORMAL --"),
    INSERT("-- INSERT --"),
    VISUAL("-- VISUAL --"),
    VISUAL_LINE("-- VISUAL LINE --"),
}

/** The last `f F t T` search, repeated by `;` and `,`. */
data class ViFind(val kind: Char, val target: Char)

/** A replayable change: the command keys plus the text typed in the Insert session it opened. */
data class ViChange(val keys: List<KeyInput>, val insertText: String = "", val visual: ViExtent? = null)

/**
 * The size of a Visual selection, so `.` can repeat a Visual change over the same extent from the cursor.
 * [lines] is the number of lines; [chars] is the character count of a one-line selection, or the number
 * of characters of the last line for a multi-line one.
 */
data class ViExtent(val linewise: Boolean, val lines: Int, val chars: Int)

/**
 * Vi mode state: the mode plus the small command parser state (pending count,
 * pending `g`, pending find kind waiting for its character, last find, and the
 * remembered column for `j`/`k`).
 */
data class ViState(
    val mode: ViMode = ViMode.NORMAL,
    val count: Int? = null,
    val pendingG: Boolean = false,
    val pendingFind: Char? = null,
    val lastFind: ViFind? = null,
    val column: Int? = null,
    val op: Char? = null,
    val opCount: Int? = null,
    val pendingR: Boolean = false,
    val register: ViRegister? = null,
    val undo: UndoStack = UndoStack(),
    val redo: UndoStack = UndoStack(),
    val lastChange: ViChange? = null,
    /** Keys of the command being typed, kept for `.`. */
    val recording: List<KeyInput> = emptyList(),
    /** Text before the command that opened the current Insert session (its undo step). */
    val preInsert: EditorText? = null,
    /** Text right after the command that opened the current Insert session. */
    val insertStart: EditorText? = null,
    /** Visual mode: the fixed end of the selection and the moving end (the cursor), both inclusive offsets. */
    val anchor: Int = 0,
    val head: Int = 0,
    /** Extent of the Visual change that opened the current Insert session (for `.`). */
    val visualExtent: ViExtent? = null,
) : ModeState {
    val pending: Boolean get() = count != null || pendingG || pendingFind != null || op != null || pendingR

    /** Same mode and memory, with the half-typed command dropped. */
    fun cleared(keepColumn: Boolean = false) =
        copy(count = null, pendingG = false, pendingFind = null, op = null, opCount = null, pendingR = false, column = if (keepColumn) column else null)
}
