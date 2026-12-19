package scratchpad.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class AppTest {
    @Test
    fun rendersPlaceholderOffscreen() = runComposeUiTest {
        setContent { App() }
        onNodeWithText(PLACEHOLDER_TEXT).assertIsDisplayed()
    }
}
