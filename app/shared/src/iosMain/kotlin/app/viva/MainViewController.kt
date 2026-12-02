package app.viva

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/** Entry point called from Swift (`MainViewControllerKt.mainViewController()`). */
fun mainViewController(): UIViewController = ComposeUIViewController { App() }
