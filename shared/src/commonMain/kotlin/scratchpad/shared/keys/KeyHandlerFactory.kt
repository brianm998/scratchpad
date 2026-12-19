package scratchpad.shared.keys

import scratchpad.shared.settings.EditingMode

object KeyHandlerFactory {
    fun create(mode: EditingMode): KeyHandler = when (mode) {
        EditingMode.NATIVE -> NativeKeyHandler
        EditingMode.EMACS -> scratchpad.shared.keys.emacs.EmacsKeyHandler
        EditingMode.VI -> scratchpad.shared.keys.vi.ViKeyHandler
    }
}
