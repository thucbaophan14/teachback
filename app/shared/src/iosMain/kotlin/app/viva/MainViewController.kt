package app.viva

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

private val container by lazy { createAppContainer() }

/** Entry point called from Swift (`MainViewControllerKt.mainViewController()`). */
fun mainViewController(): UIViewController = ComposeUIViewController { App(container) }
