package app.viva.platform

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** A finished recording: a WAV file, 16 kHz mono 16-bit (SPEC 3.2). */
data class Recording(val path: String, val durationMs: Long)

/** Records the microphone to a WAV file, 16 kHz mono 16-bit on every platform (SPEC 3.2). */
interface AudioRecorder {
    /** Input level in 0..1 for the level meter, emitted while collected. */
    val levels: Flow<Float>

    /** Starts recording. Throws [IllegalStateException] with a readable message when the microphone fails. */
    suspend fun start(outputPath: String)

    suspend fun stop(): Recording

    /** Stops recording and deletes the file. */
    fun cancel()
}

/** Plays part of a recording, for example the seconds around an evidence quote (SPEC 5.5). */
interface AudioPlayer {
    val positionMs: StateFlow<Long>
    val isPlaying: StateFlow<Boolean>

    /** Opens a WAV file. Throws [IllegalStateException] with a readable message when it cannot be played. */
    suspend fun load(path: String)

    /** Plays from [fromMs] to [toMs], or to the end when [toMs] is `null`. */
    fun play(fromMs: Long, toMs: Long? = null)

    fun stop()
}

/** Reads text aloud with the system voice, for example the follow-up question. */
interface TextSpeaker {
    /** `false` when this device has no voice; the speaker button is then hidden. */
    val isAvailable: Boolean
    val isSpeaking: StateFlow<Boolean>

    /** Reads [text] aloud, interrupting anything it was reading. */
    fun speak(text: String)

    fun stop()
}

/** Asks for microphone access. Returns `true` when recording is allowed. */
fun interface MicPermission {
    suspend fun request(): Boolean
}

/** Platform folders the app writes to. */
interface AppDirs {
    /** Folder for recordings. It may be cleared by the system. */
    val cacheDir: String
}
