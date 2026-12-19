package scratchpad.desktop

import androidx.compose.ui.input.key.KeyEventType
import scratchpad.desktop.platform.isStrayControlChar
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StrayControlCharTest {
    @Test fun typedCharWhileCtrlHeldIsSwallowed() = assertTrue(isStrayControlChar(KeyEventType.Unknown, true))
    @Test fun typedCharWithoutCtrlIsKept() = assertFalse(isStrayControlChar(KeyEventType.Unknown, false))
    @Test fun keyDownIsNotStray() = assertFalse(isStrayControlChar(KeyEventType.KeyDown, true))
}
