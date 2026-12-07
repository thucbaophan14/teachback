package app.viva

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() {
    val container = createAppContainer()
    application {
        Window(onCloseRequest = ::exitApplication, title = "TeachBack") {
            App(container)
        }
    }
}
