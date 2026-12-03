package app.viva.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.CompletableDeferred

/**
 * Asks for `RECORD_AUDIO` at run time (SPEC 3.2). The launcher belongs to the current activity;
 * a request still waiting when the activity is recreated is answered by the new one.
 */
class AndroidMicPermission internal constructor(private val context: () -> Context) : MicPermission {
    private var launcher: ActivityResultLauncher<String>? = null
    private var pending: CompletableDeferred<Boolean>? = null

    internal fun attach(activity: ComponentActivity) {
        val registered = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            pending?.complete(granted)
            pending = null
        }
        launcher = registered
        activity.lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_DESTROY && launcher === registered) launcher = null
            },
        )
    }

    override suspend fun request(): Boolean {
        val granted = context().checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val active = launcher
        return when {
            granted -> true
            active == null -> false
            else -> (pending ?: ask(active)).await()
        }
    }

    private fun ask(active: ActivityResultLauncher<String>) = CompletableDeferred<Boolean>().also {
        pending = it
        active.launch(Manifest.permission.RECORD_AUDIO)
    }
}
