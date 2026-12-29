package scratchpad.shared.keys

import scratchpad.shared.keys.emacs.EmacsKeyHandler
import scratchpad.shared.keys.emacs.SearchMemory
import scratchpad.shared.settings.EditingMode

object KeyHandlerFactory {
    /** A handler for [mode]; an emacs handler made here has a search memory of its own. */
    fun create(mode: EditingMode): KeyHandler = create(mode, SearchMemory())

    /**
     * A new factory whose emacs handlers all share one [SearchMemory]. Two calls give factories that
     * share nothing.
     */
    fun withSharedSearches(memory: SearchMemory = SearchMemory()): (EditingMode) -> KeyHandler =
        { mode -> create(mode, memory) }

    private fun create(mode: EditingMode, memory: SearchMemory): KeyHandler = when (mode) {
        EditingMode.NATIVE -> NativeKeyHandler
        EditingMode.EMACS -> EmacsKeyHandler(memory)
        EditingMode.VI -> scratchpad.shared.keys.vi.ViKeyHandler
    }
}
