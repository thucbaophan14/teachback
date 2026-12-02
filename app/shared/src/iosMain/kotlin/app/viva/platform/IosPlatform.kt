package app.viva.platform

import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFAudio.AVAudioApplication
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import kotlin.coroutines.resume

/** Shows the system prompt the first time; later calls return the stored answer. */
class IosMicPermission : MicPermission {
    override suspend fun request(): Boolean = suspendCancellableCoroutine { continuation ->
        AVAudioApplication.requestRecordPermissionWithCompletionHandler { granted -> continuation.resume(granted) }
    }
}

class IosAppDirs : AppDirs {
    override val cacheDir: String =
        NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String
}
