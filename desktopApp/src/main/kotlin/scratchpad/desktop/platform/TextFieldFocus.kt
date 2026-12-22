package scratchpad.desktop.platform

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Tracks whether a mode-handled text field has focus and whether the editing mode
 * (emacs/vi) owns plain Ctrl-N / Ctrl-F there. On Windows/Linux those chords go to the
 * mode in that case; everywhere else they stay app shortcuts.
 */
class TextFieldFocus(modeOwnsCtrl: Boolean = false) {
    var focused by mutableStateOf(false)
    var modeOwnsCtrl by mutableStateOf(modeOwnsCtrl)

    /** One for all fields, see [TypedEventGuard]. */
    val typedEvents = TypedEventGuard()

    val claimsCtrlNF: Boolean get() = focused && modeOwnsCtrl
}

/** Without an [scratchpad.desktop.App] around, a modal field is always a mode field. */
val LocalTextFieldFocus = compositionLocalOf { TextFieldFocus(modeOwnsCtrl = true) }
