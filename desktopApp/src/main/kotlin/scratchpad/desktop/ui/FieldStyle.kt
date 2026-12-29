package scratchpad.desktop.ui

import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** The one definition of how typed-in fields look: white fill, light gray border, darker when focused. */
object FieldStyle {
    val Container = Color(0xFFFFFFFF)
    val UnfocusedBorder = Color(0xFFC4C4C4)
    val FocusedBorder = Color(0xFF7A7A7A)
}

/** Colors for every text field: white container, gray borders; the error border stays the theme's red. */
@Composable
fun fieldColors(): TextFieldColors =
    OutlinedTextFieldDefaults.colors(
        focusedContainerColor = FieldStyle.Container,
        unfocusedContainerColor = FieldStyle.Container,
        errorContainerColor = FieldStyle.Container,
        focusedBorderColor = FieldStyle.FocusedBorder,
        unfocusedBorderColor = FieldStyle.UnfocusedBorder,
    )
