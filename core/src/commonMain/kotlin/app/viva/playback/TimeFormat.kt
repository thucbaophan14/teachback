package app.viva.playback

private const val MS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L

/** Formats a duration as `mm:ss`, for example `formatMs(73_400) == "01:13"` (SPEC 5.5). */
fun formatMs(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0) / MS_PER_SECOND
    val minutes = totalSeconds / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
}
