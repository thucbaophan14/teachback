package app.viva.android

import android.app.Application
import app.viva.AppContainer
import app.viva.createAppContainer
import app.viva.platform.AndroidPlatform
import app.viva.student.ANDROID_EMULATOR_SERVER_URL

/** Owns the [AppContainer] so it outlives activity re-creation. */
class VivaApplication : Application() {
    val container: AppContainer by lazy { createAppContainer(defaultServerUrl = ANDROID_EMULATOR_SERVER_URL) }

    override fun onCreate() {
        super.onCreate()
        AndroidPlatform.init(this)
    }
}
