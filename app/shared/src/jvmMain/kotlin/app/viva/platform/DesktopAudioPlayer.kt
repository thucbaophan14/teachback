package app.viva.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.UnsupportedAudioFileException

/** Plays a WAV file with a `javax.sound` [Clip] and stops at the end of the requested window. */
class DesktopAudioPlayer : AudioPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var clip: Clip? = null
    private var ticker: Job? = null

    private val position = MutableStateFlow(0L)
    private val playing = MutableStateFlow(false)
    override val positionMs: StateFlow<Long> = position.asStateFlow()
    override val isPlaying: StateFlow<Boolean> = playing.asStateFlow()

    override suspend fun load(path: String) {
        stop()
        clip?.close()
        clip = withContext(Dispatchers.IO) {
            try {
                AudioSystem.getAudioInputStream(File(path)).use { stream ->
                    AudioSystem.getClip().apply { open(stream) }
                }
            } catch (e: UnsupportedAudioFileException) {
                throw IllegalStateException("This recording cannot be played.", e)
            } catch (e: IOException) {
                throw IllegalStateException("This recording cannot be read.", e)
            } catch (e: LineUnavailableException) {
                throw IllegalStateException("No audio output is available.", e)
            }
        }
    }

    override fun play(fromMs: Long, toMs: Long?) {
        val active = clip ?: return
        ticker?.cancel()
        active.stop()
        active.microsecondPosition = fromMs * MICROS_PER_MS
        active.start()
        playing.value = true
        ticker = scope.launch {
            // The clip needs a moment to report that it is running.
            delay(TICK_MS)
            while (isActive) {
                val now = active.microsecondPosition / MICROS_PER_MS
                position.value = now
                if (!active.isRunning || (toMs != null && now >= toMs)) break
                delay(TICK_MS)
            }
            active.stop()
            playing.value = false
        }
    }

    override fun stop() {
        ticker?.cancel()
        ticker = null
        clip?.stop()
        playing.value = false
    }

    private companion object {
        const val TICK_MS = 50L
        const val MICROS_PER_MS = 1_000L
    }
}
