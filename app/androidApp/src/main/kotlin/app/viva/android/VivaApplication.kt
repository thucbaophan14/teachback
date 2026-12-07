package app.viva.android

import android.app.Application
import app.viva.AppContainer
import app.viva.createAppContainer
import app.viva.platform.AndroidPlatform

/** Owns the [AppContainer] so it outlives activity re-creation. */
class VivaApplication : Application() {
    val container: AppContainer by lazy { createAppContainer() }

    override fun onCreate() {
        super.onCreate()
        AndroidPlatform.init(this)
    }
}
