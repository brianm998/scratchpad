package scratchpad.desktop.platform

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

val isMac: Boolean = System.getProperty("os.name").lowercase().contains("mac")

/** Whether the Mac keymap applies; tests override it to cover both keymaps. */
val LocalMac = androidx.compose.runtime.compositionLocalOf { isMac }

/** Cmd-Shift-C on macOS, Ctrl-Shift-C elsewhere: copies the open item. */
fun isCopyShortcut(e: KeyEvent, mac: Boolean = isMac): Boolean =
    e.type == KeyEventType.KeyDown && e.key == Key.C && e.isShiftPressed &&
        (if (mac) e.isMetaPressed else e.isCtrlPressed)

enum class NavShortcut { BACK, FORWARD }

/** Alt+Left/Right on Windows and Linux, Cmd+[ / Cmd+] on macOS. */
fun navShortcut(e: KeyEvent, mac: Boolean = isMac): NavShortcut? =
    navShortcut(e.key, e.type == KeyEventType.KeyDown, e.isAltPressed, e.isMetaPressed, mac)

fun navShortcut(key: Key, down: Boolean, alt: Boolean, meta: Boolean, mac: Boolean): NavShortcut? {
    if (!down) return null
    return if (mac) {
        if (!meta) return null
        when (key) {
            Key.LeftBracket -> NavShortcut.BACK
            Key.RightBracket -> NavShortcut.FORWARD
            else -> null
        }
    } else {
        if (!alt) return null
        when (key) {
            Key.DirectionLeft -> NavShortcut.BACK
            Key.DirectionRight -> NavShortcut.FORWARD
            else -> null
        }
    }
}

enum class FontZoom { BIGGER, SMALLER, RESET }

/** Cmd (macOS) or Ctrl (elsewhere) with `=`/`+`/numpad add, `-`/numpad subtract, or `0`. */
fun fontZoomShortcut(e: KeyEvent, mac: Boolean = isMac): FontZoom? =
    fontZoomShortcut(e.key, e.type == KeyEventType.KeyDown, if (mac) e.isMetaPressed else e.isCtrlPressed, e.isAltPressed)

fun fontZoomShortcut(key: Key, down: Boolean, modifier: Boolean, alt: Boolean = false): FontZoom? {
    if (!down || !modifier || alt) return null
    return when (key) {
        Key.Equals, Key.Plus, Key.NumPadAdd -> FontZoom.BIGGER
        Key.Minus, Key.NumPadSubtract -> FontZoom.SMALLER
        Key.Zero, Key.NumPad0 -> FontZoom.RESET
        else -> null
    }
}

enum class AppChord { NEW_ITEM, FIND }

/**
 * New item / find: Cmd-N / Cmd-F on macOS; Ctrl-Shift-N / Ctrl-Shift-F on Windows and
 * Linux in every mode, plus plain Ctrl-N / Ctrl-F unless [modeOwnsCtrlNF] (a text field
 * with focus in emacs/vi mode, where those go to the mode).
 */
fun appChord(e: KeyEvent, mac: Boolean = isMac, modeOwnsCtrlNF: Boolean = false): AppChord? {
    if (e.type != KeyEventType.KeyDown) return null
    val chord = when (e.key) {
        Key.N -> AppChord.NEW_ITEM
        Key.F -> AppChord.FIND
        else -> return null
    }
    if (mac) return if (e.isMetaPressed) chord else null
    if (!e.isCtrlPressed) return null
    return if (e.isShiftPressed || !modeOwnsCtrlNF) chord else null
}

/**
 * Shortcuts the app owns. They are handled at window level before any text field
 * and never reach a key handler: navigation, new item, find, copy, and on macOS
 * every Cmd chord (the native handler leaves those to the field itself).
 */
fun isAppShortcut(e: KeyEvent, mac: Boolean = isMac, modeOwnsCtrlNF: Boolean = false): Boolean {
    if (navShortcut(e, mac) != null) return true
    if (mac) return e.isMetaPressed
    return e.isCtrlPressed &&
        (appChord(e, mac, modeOwnsCtrlNF) != null || isCopyShortcut(e, mac) || fontZoomShortcut(e, mac) != null)
}

/** Maps a Compose key event to the platform-independent [scratchpad.shared.keys.KeyInput]. */
fun KeyEvent.toKeyInput(): scratchpad.shared.keys.KeyInput {
    val name = keyName(key)
    val cp = utf16CodePoint
    val ctrl = isCtrlPressed
    val cmd = isMetaPressed
    val char = if (!ctrl && !cmd && cp >= 32 && cp != 127 && Character.isBmpCodePoint(cp)) cp.toChar() else null
    return scratchpad.shared.keys.KeyInput(name, char, ctrl, isAltPressed, isShiftPressed, cmd)
}

private val namedKeys: Map<Key, String> = mapOf(
    Key.DirectionLeft to scratchpad.shared.keys.Keys.LEFT,
    Key.DirectionRight to scratchpad.shared.keys.Keys.RIGHT,
    Key.DirectionUp to scratchpad.shared.keys.Keys.UP,
    Key.DirectionDown to scratchpad.shared.keys.Keys.DOWN,
    Key.MoveHome to scratchpad.shared.keys.Keys.HOME,
    Key.MoveEnd to scratchpad.shared.keys.Keys.END,
    Key.Escape to scratchpad.shared.keys.Keys.ESCAPE,
    Key.Enter to scratchpad.shared.keys.Keys.ENTER,
    Key.Tab to scratchpad.shared.keys.Keys.TAB,
    Key.Backspace to scratchpad.shared.keys.Keys.BACKSPACE,
    Key.Delete to scratchpad.shared.keys.Keys.DELETE,
    Key.Spacebar to scratchpad.shared.keys.Keys.SPACE,
    Key.LeftBracket to "[",
    Key.RightBracket to "]",
    Key.Slash to "/",
    Key.Minus to "-",
    Key.Equals to "=",
    Key.Comma to ",",
    Key.Period to ".",
    Key.Semicolon to ";",
    Key.Apostrophe to "'",
    Key.Backslash to "\\",
    Key.Grave to "`",
    Key.CtrlLeft to "ctrlleft",
    Key.CtrlRight to "ctrlright",
    Key.ShiftLeft to "shiftleft",
    Key.ShiftRight to "shiftright",
    Key.AltLeft to "altleft",
    Key.AltRight to "altright",
    Key.MetaLeft to "metaleft",
    Key.MetaRight to "metaright",
    Key.CapsLock to "capslock",
    Key.NumLock to "numlock",
    Key.ScrollLock to "scrolllock",
)

private fun keyName(key: Key): String {
    namedKeys[key]?.let { return it }
    val s = key.toString() // "Key: A"
    val tail = s.substringAfterLast(' ')
    return tail.lowercase()
}

/**
 * On macOS a consumed Ctrl chord is still followed by a typed-character event
 * (type Unknown, key code 0), which would insert e.g. a space after C-space and clear the
 * mark. While Ctrl is held such an event is never text the user wants.
 */
fun isStrayControlChar(type: KeyEventType, ctrl: Boolean): Boolean = ctrl && type == KeyEventType.Unknown
