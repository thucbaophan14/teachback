package app.viva.platform

import android.media.MediaPlayer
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
import java.io.IOException

/** Plays a WAV file with [MediaPlayer] and stops at the end of the requested window. */
class AndroidAudioPlayer : AudioPlayer {
    // MediaPlayer is driven from the main thread only.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: MediaPlayer? = null
    private var ticker: Job? = null

    private val position = MutableStateFlow(0L)
    private val playing = MutableStateFlow(false)
    override val positionMs: StateFlow<Long> = position.asStateFlow()
    override val isPlaying: StateFlow<Boolean> = playing.asStateFlow()

    override suspend fun load(path: String) {
        withContext(Dispatchers.Main) {
            stop()
            player?.release()
            player = null
        }
        val prepared = withContext(Dispatchers.IO) {
            val media = MediaPlayer()
            try {
                media.setDataSource(path)
                media.prepare()
                media
            } catch (e: IOException) {
                media.release()
                throw IllegalStateException("This recording cannot be read.", e)
            } catch (e: IllegalStateException) {
                media.release()
                throw IllegalStateException("This recording cannot be played.", e)
            }
        }
        withContext(Dispatchers.Main) { player = prepared }
    }

    override fun play(fromMs: Long, toMs: Long?) {
        val active = player ?: return
        ticker?.cancel()
        if (active.isPlaying) active.pause()
        active.seekTo(fromMs.toInt())
        active.start()
        playing.value = true
        ticker = scope.launch {
            while (isActive) {
                val now = active.currentPosition.toLong()
                position.value = now
                if (!active.isPlaying || (toMs != null && now >= toMs)) break
                delay(TICK_MS)
            }
            if (active.isPlaying) active.pause()
            playing.value = false
        }
    }

    override fun stop() {
        ticker?.cancel()
        ticker = null
        player?.let { if (it.isPlaying) it.pause() }
        playing.value = false
    }

    private companion object {
        const val TICK_MS = 50L
    }
}
