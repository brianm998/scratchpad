package scratchpad.shared.keys

/** Well-known key names used in [KeyInput.key]. Letters and digits use their lower-case character. */
object Keys {
    const val LEFT = "Left"
    const val RIGHT = "Right"
    const val UP = "Up"
    const val DOWN = "Down"
    const val HOME = "Home"
    const val END = "End"
    const val ESCAPE = "Escape"
    const val ENTER = "Enter"
    const val TAB = "Tab"
    const val BACKSPACE = "Backspace"
    const val DELETE = "Delete"
    const val SPACE = "Space"
}

/**
 * A platform-independent key press. [key] is a name from [Keys] or the lower-case
 * character of the physical key (`"a"`, `"["`, `"/"`); [char] is the character the
 * press would type, if any. [alt] is Meta in emacs terms (Option on macOS).
 */
data class KeyInput(
    val key: String,
    val char: Char? = null,
    val ctrl: Boolean = false,
    val alt: Boolean = false,
    val shift: Boolean = false,
    val cmd: Boolean = false,
)

/** Page size assumed when the screen height is unknown. */
const val DEFAULT_PAGE_LINES = 20

/** Screen layout of a field, so C-n / C-p can move by wrapped (visual) line like emacs does. */
interface VisualLines {
    /**
     * Moves [pos] one visual line up ([dir] -1) or down (+1), keeping the horizontal position
     * [goalX] (null: the current one). Returns the new offset and the goal x to keep, or the
     * unchanged offset on the first/last visual line.
     */
    fun moveVertical(pos: Int, dir: Int, goalX: Int?): Pair<Int, Int>

    /** Number of visual lines visible at once, for C-v / M-v. */
    val pageLines: Int get() = DEFAULT_PAGE_LINES
}

/** Text of a field with its selection; [selectionStart] == [selectionEnd] is a cursor. */
data class EditorText(
    val text: String,
    val selectionStart: Int = text.length,
    val selectionEnd: Int = selectionStart,
    /** How the field wraps the text on screen, when the UI can tell; null means logical lines only. */
    val visual: VisualLines? = null,
    /** Finished incremental searches shared by all fields, newest first; supplied by the UI like [visual]. */
    val recentSearches: List<String> = emptyList(),
) {
    init {
        require(selectionStart in 0..text.length && selectionEnd in 0..text.length) { "selection outside text" }
    }

    val cursor: Int get() = selectionEnd
    val hasSelection: Boolean get() = selectionStart != selectionEnd
}

enum class FieldKind { TITLE, BODY }

/** An incremental search as the UI draws it. Ranges are [start, end) offsets written as `start until end`. */
data class SearchView(
    val forward: Boolean,
    val matched: String,
    val failingPart: String,
    val failing: Boolean,
    val wrapped: Boolean,
    val current: IntRange?,
    val all: List<IntRange>,
) {
    /** The line shown under the field, as emacs words it: `Failing I-search backward: `. */
    val prompt: String
        get() = buildString {
            if (failing) append("Failing ")
            if (wrapped) append(if (failing) "wrapped " else "Wrapped ")
            append("I-search")
            if (!forward) append(" backward")
            append(": ")
        }
}

/** State a handler keeps between keystrokes. Each handler defines its own subtypes. */
interface ModeState {
    /** Offset of an active emacs mark: the region between it and the cursor is shown highlighted. */
    fun markAnchor(): Int? = null

    /** What the UI needs to draw an incremental search over [text]; null when none is active. */
    fun searchView(text: String): SearchView? = null

    /** Stateless: used by the native handler and as the initial state. */
    object None : ModeState
}

sealed interface KeyEffect {
    data class WriteClipboard(val text: String) : KeyEffect
    data object FocusTitle : KeyEffect
    data object FocusBody : KeyEffect

    /** An incremental search ended with this non-empty query; the UI adds it to the shared history. */
    data class RememberSearch(val text: String) : KeyEffect
}

class KeyResult(
    val text: EditorText,
    val modeState: ModeState,
    val consumed: Boolean,
    val effects: List<KeyEffect> = emptyList(),
)

/** Read/write access to the system clipboard for kill and yank. */
interface ClipboardPort {
    fun read(): String?
    fun write(text: String)
}

/** Pure keymap layer in front of a text field. */
interface KeyHandler {
    fun initialState(field: FieldKind, isNewItem: Boolean = false): ModeState = ModeState.None

    fun handle(
        state: ModeState,
        input: KeyInput,
        text: EditorText,
        field: FieldKind,
        clipboard: ClipboardPort,
    ): KeyResult

    /** Called when the field's text changed without the handler producing it (normal typing). */
    fun onTextChanged(state: ModeState, old: EditorText, new: EditorText): ModeState = state

    /**
     * Called when the selection changed without the handler (a mouse click) and when the field
     * lost focus: whatever the mode keeps open across keystrokes (an incremental search) ends.
     */
    fun interrupted(state: ModeState): ModeState = state
}

/** Platform native: the text field behaves as usual, nothing is consumed. */
object NativeKeyHandler : KeyHandler {
    override fun handle(
        state: ModeState,
        input: KeyInput,
        text: EditorText,
        field: FieldKind,
        clipboard: ClipboardPort,
    ) = KeyResult(text, state, consumed = false)
}
