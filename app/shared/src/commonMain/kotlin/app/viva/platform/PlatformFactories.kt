package app.viva.platform

// Factories for the platform implementations (SPEC 3.2). Only these functions use expect/actual;
// everything else in the app works with the interfaces in Audio.kt.

expect fun createAudioRecorder(): AudioRecorder

expect fun createAudioPlayer(): AudioPlayer

expect fun createTextSpeaker(): TextSpeaker

expect fun createMicPermission(): MicPermission

expect fun createAppDirs(): AppDirs
