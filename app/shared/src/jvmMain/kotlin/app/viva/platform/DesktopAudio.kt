package app.viva.platform

import app.viva.audio.AudioFormat
import app.viva.audio.wavHeader
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import java.io.File
import kotlin.time.TimeSource

/**
 * Desktop stand-in until the `javax.sound` recorder exists: it writes a silent WAV file as long as
 * the recording ran, so the whole student flow can be tried against the mock server.
 */
class SilentAudioRecorder : AudioRecorder {
    private var outputPath: String? = null
    private var startedAt: TimeSource.Monotonic.ValueTimeMark? = null

    override val levels: Flow<Float> = flowOf(0f)

    override suspend fun start(outputPath: String) {
        this.outputPath = outputPath
        startedAt = TimeSource.Monotonic.markNow()
    }

    override suspend fun stop(): Recording {
        val path = checkNotNull(outputPath) { "Recording has not started." }
        val durationMs = checkNotNull(startedAt).elapsedNow().inWholeMilliseconds
        val dataBytes = durationMs * AudioFormat.BYTES_PER_SECOND / MS_PER_SECOND
        File(path).writeBytes(wavHeader(dataBytes) + ByteArray(dataBytes.toInt()))
        outputPath = null
        return Recording(path, durationMs)
    }

    override fun cancel() {
        outputPath = null
    }

    private companion object {
        const val MS_PER_SECOND = 1_000L
    }
}

/** Desktop stand-in until the `javax.sound` player exists: playing does nothing. */
class SilentAudioPlayer : AudioPlayer {
    override val positionMs: StateFlow<Long> = MutableStateFlow(0L).asStateFlow()
    override val isPlaying: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    override suspend fun load(path: String) = Unit

    override fun play(fromMs: Long, toMs: Long?) = Unit

    override fun stop() = Unit
}

class DesktopAppDirs : AppDirs {
    override val cacheDir: String =
        File(System.getProperty("java.io.tmpdir"), "viva").apply { mkdirs() }.absolutePath
}
