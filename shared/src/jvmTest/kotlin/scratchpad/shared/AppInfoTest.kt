package scratchpad.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class AppInfoTest {
    @Test
    fun nameIsScratchPad() {
        assertEquals("ScratchPad", AppInfo.name)
    }
}
