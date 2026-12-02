package app.viva.playback

import app.viva.model.Evidence
import app.viva.model.Transcript

/** The part of a recording to play for one evidence quote. `toMs == null` plays to the end. */
data class PlaybackWindow(val fromMs: Long, val toMs: Long?)

/** Padding around an evidence quote: start 1 s early, stop 1 s after the segment (SPEC 5.5). */
const val PLAYBACK_PADDING_MS = 1_000L

fun playbackWindow(evidence: Evidence, transcript: Transcript): PlaybackWindow {
    val segment = transcript.segment(evidence.segmentId)
    val start = segment?.startMs ?: evidence.startMs
    return PlaybackWindow(
        fromMs = (start - PLAYBACK_PADDING_MS).coerceAtLeast(0),
        toMs = segment?.let { it.endMs + PLAYBACK_PADDING_MS },
    )
}
