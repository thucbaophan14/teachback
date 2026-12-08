package app.viva.server.ai

import app.viva.model.Topic
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Stops calling [live] for [pause] after a live transcription fails, and fails fast meanwhile. Live
 * chunks arrive every few seconds from every student recording, so without a pause one provider
 * outage or a bad key becomes a stream of failed calls, which can get the key disabled.
 */
class CoolingLiveTranscriber(
    private val live: LiveTranscriber,
    private val pause: Duration = DefaultPause,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : LiveTranscriber {
    @Volatile
    private var pausedUntil: TimeMark? = null

    override suspend fun transcribeLive(topic: Topic, audio: File, startMs: Long): String {
        if (pausedUntil?.hasNotPassedNow() == true) {
            throw AiProviderException("Live transcription is paused after a failed call.")
        }
        return try {
            live.transcribeLive(topic, audio, startMs)
        } catch (e: AiProviderException) {
            pausedUntil = timeSource.markNow() + pause
            throw e
        }
    }

    companion object {
        val DefaultPause: Duration = 1.minutes
    }
}
