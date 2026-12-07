package app.viva.platform

actual fun createAudioRecorder(): AudioRecorder = IosAudioRecorder()

actual fun createAudioPlayer(): AudioPlayer = IosAudioPlayer()

actual fun createTextSpeaker(): TextSpeaker = IosTextSpeaker()

actual fun createMicPermission(): MicPermission = IosMicPermission()

actual fun createAppDirs(): AppDirs = IosAppDirs()
