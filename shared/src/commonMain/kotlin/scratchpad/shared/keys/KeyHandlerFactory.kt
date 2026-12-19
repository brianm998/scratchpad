package scratchpad.shared.keys

import scratchpad.shared.settings.EditingMode

object KeyHandlerFactory {
    /** Emacs and vi handlers arrive in later tasks; until then they fall back to native. */
    fun create(mode: EditingMode): KeyHandler = when (mode) {
        EditingMode.NATIVE -> NativeKeyHandler
        EditingMode.EMACS -> NativeKeyHandler
        EditingMode.VI -> NativeKeyHandler
    }
}
