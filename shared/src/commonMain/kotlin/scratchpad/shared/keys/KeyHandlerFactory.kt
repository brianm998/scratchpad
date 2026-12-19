package scratchpad.shared.keys

import scratchpad.shared.settings.EditingMode

object KeyHandlerFactory {
    /** Emacs arrives in a later task; until then they fall back to native. */
    fun create(mode: EditingMode): KeyHandler = when (mode) {
        EditingMode.NATIVE -> NativeKeyHandler
        EditingMode.EMACS -> NativeKeyHandler
        EditingMode.VI -> scratchpad.shared.keys.vi.ViKeyHandler
    }
}
