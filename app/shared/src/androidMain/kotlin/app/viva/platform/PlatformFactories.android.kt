package app.viva.platform

actual fun createAudioRecorder(): AudioRecorder = AndroidAudioRecorder(AndroidPlatform.context)

actual fun createAudioPlayer(): AudioPlayer = AndroidAudioPlayer()

actual fun createTextSpeaker(): TextSpeaker = AndroidTextSpeaker(AndroidPlatform.context)

actual fun createMicPermission(): MicPermission = AndroidPlatform.micPermission

actual fun createAppDirs(): AppDirs = object : AppDirs {
    override val cacheDir: String = AndroidPlatform.context.cacheDir.absolutePath
}
