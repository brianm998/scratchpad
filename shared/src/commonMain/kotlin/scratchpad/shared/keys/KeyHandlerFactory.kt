package scratchpad.shared.keys

import scratchpad.shared.settings.EditingMode

object KeyHandlerFactory {
    /** The vi handler arrives in a later task; until then it falls back to native. */
    fun create(mode: EditingMode): KeyHandler = when (mode) {
        EditingMode.NATIVE -> NativeKeyHandler
        EditingMode.EMACS -> scratchpad.shared.keys.emacs.EmacsKeyHandler
        EditingMode.VI -> NativeKeyHandler
    }
}
