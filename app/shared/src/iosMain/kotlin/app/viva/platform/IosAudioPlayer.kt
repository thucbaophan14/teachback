@file:OptIn(ExperimentalForeignApi::class)

package app.viva.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioPlayer
import platform.Foundation.NSURL

/** `AVAudioPlayer` that stops itself at the end of the requested window. */
class IosAudioPlayer : AudioPlayer {
    private val scope = MainScope()
    private var player: AVAudioPlayer? = null
    private var ticker: Job? = null

    private val position = MutableStateFlow(0L)
    private val playing = MutableStateFlow(false)
    override val positionMs: StateFlow<Long> = position.asStateFlow()
    override val isPlaying: StateFlow<Boolean> = playing.asStateFlow()

    override suspend fun load(path: String) {
        stop()
        activateAudioSession()
        val newPlayer = AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(path), error = null)
        check(newPlayer.prepareToPlay()) { "This recording cannot be played." }
        player = newPlayer
    }

    override fun play(fromMs: Long, toMs: Long?) {
        val active = player ?: return
        ticker?.cancel()
        active.currentTime = fromMs / MS_PER_SECOND
        active.play()
        playing.value = true
        ticker = scope.launch {
            while (isActive) {
                val now = (active.currentTime * MS_PER_SECOND).toLong()
                position.value = now
                if (!active.playing || (toMs != null && now >= toMs)) break
                delay(TICK_MS)
            }
            active.stop()
            playing.value = false
        }
    }

    override fun stop() {
        ticker?.cancel()
        ticker = null
        player?.stop()
        playing.value = false
    }

    private companion object {
        const val TICK_MS = 50L
        const val MS_PER_SECOND = 1_000.0
    }
}
