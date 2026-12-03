package app.viva.platform

import android.content.Context
import androidx.activity.ComponentActivity

/**
 * The Android pieces the platform implementations need. The application calls [init] once at start-up
 * and every activity calls [attach] in `onCreate`, so the factories in this source set can stay argument-free.
 */
object AndroidPlatform {
    private var appContext: Context? = null

    internal val context: Context
        get() = checkNotNull(appContext) { "AndroidPlatform.init was not called." }

    internal val micPermission = AndroidMicPermission { context }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** Lets the microphone permission dialog open from [activity]. */
    fun attach(activity: ComponentActivity) = micPermission.attach(activity)
}
