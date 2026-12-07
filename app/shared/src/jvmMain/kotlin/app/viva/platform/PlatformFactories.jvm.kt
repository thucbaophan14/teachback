package app.viva.platform

actual fun createAudioRecorder(): AudioRecorder = DesktopAudioRecorder()

actual fun createAudioPlayer(): AudioPlayer = DesktopAudioPlayer()

actual fun createTextSpeaker(): TextSpeaker = DesktopTextSpeaker()

// A desktop JVM can open the microphone without asking (SPEC 3.2).
actual fun createMicPermission(): MicPermission = MicPermission { true }

actual fun createAppDirs(): AppDirs = DesktopAppDirs()
