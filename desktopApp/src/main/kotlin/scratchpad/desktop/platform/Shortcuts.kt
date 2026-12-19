package scratchpad.desktop.platform

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

val isMac: Boolean = System.getProperty("os.name").lowercase().contains("mac")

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
