package app.viva

import androidx.compose.runtime.Composable
import app.viva.ui.VivaNavHost
import app.viva.ui.common.VivaTheme

/** Root of the shared UI. Each platform entry point creates the [container] once and passes it in. */
@Composable
fun App(container: AppContainer) {
    VivaTheme { VivaNavHost(container) }
}
