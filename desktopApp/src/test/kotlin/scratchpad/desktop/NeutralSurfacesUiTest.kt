package scratchpad.desktop

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class NeutralSurfacesUiTest {
    @Test
    fun dialogIsDrawnOnNeutralGray() = runComposeUiTest {
        var container = Color.Unspecified
        setContent {
            MaterialTheme(colorScheme = scratchPadColors) {
                container = AlertDialogDefaults.containerColor
                AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { Text("Dialog body") })
            }
        }
        waitForIdle()
        onNodeWithText("Dialog body").assertExists()
        assertEquals(Color(0xFFEEEEEE), container)
    }

    @Test
    fun dropdownMenuIsDrawnOnNeutralGray() = runComposeUiTest {
        var container = Color.Unspecified
        setContent {
            MaterialTheme(colorScheme = scratchPadColors) {
                container = MenuDefaults.containerColor
                DropdownMenu(expanded = true, onDismissRequest = {}) { Text("Menu entry") }
            }
        }
        waitForIdle()
        onNodeWithText("Menu entry").assertExists()
        assertEquals(Color(0xFFF2F2F2), container)
    }

    @Test
    fun everySurfaceRoleIsNeutral() {
        val c = scratchPadColors
        listOf(
            c.background, c.surface, c.surfaceVariant, c.surfaceBright, c.surfaceDim,
            c.surfaceContainerLowest, c.surfaceContainerLow, c.surfaceContainer,
            c.surfaceContainerHigh, c.surfaceContainerHighest,
        ).forEach { assertTrue(it.red == it.green && it.green == it.blue, "not neutral: $it") }
    }
}
