package app.viva.student

import app.viva.audio.AudioFormat

/** What the recording screen shows at one moment (SPEC 6.2). */
data class Countdown(
    val elapsedMs: Long,
    val remainingMs: Long,
    /** The timer turns amber once the topic's warning time is reached. */
    val isWarning: Boolean,
    /** The time limit is reached and the recording must stop. */
    val isOver: Boolean,
    /** Recordings shorter than [AudioFormat.MIN_DURATION_MS] are rejected by the server. */
    val canStop: Boolean,
)

fun countdown(elapsedMs: Long, timeLimitSec: Int, warnAtSec: Int): Countdown {
    val elapsed = elapsedMs.coerceAtLeast(0)
    val limitMs = timeLimitSec * MS_PER_SECOND
    return Countdown(
        elapsedMs = elapsed,
        remainingMs = (limitMs - elapsed).coerceAtLeast(0),
        isWarning = elapsed >= warnAtSec * MS_PER_SECOND,
        isOver = elapsed >= limitMs,
        canStop = elapsed >= AudioFormat.MIN_DURATION_MS,
    )
}

private const val MS_PER_SECOND = 1_000L
