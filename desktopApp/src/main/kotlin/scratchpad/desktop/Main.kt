package scratchpad.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import scratchpad.shared.AppInfo

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = AppInfo.name) {
        App()
    }
}
