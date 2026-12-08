package app.viva.audio

/**
 * The next piece of a recording in progress to send for live transcription, as a byte range of the
 * samples (not counting the WAV header).
 *
 * Returns `null` while less than [minMs] of new audio is available. When more than [maxMs] has piled
 * up (a slow network), only the newest [maxMs] is sent, so the outline cursor follows the student
 * instead of what they said a minute ago. Ranges always hold whole 16-bit samples.
 */
fun nextLiveChunk(availableBytes: Long, sentBytes: Long, minMs: Long, maxMs: Long): LongRange? {
    val end = availableBytes - availableBytes % SAMPLE_BYTES
    val minBytes = msToBytes(minMs)
    val maxBytes = msToBytes(maxMs)
    if (end - sentBytes < minBytes) return null
    val start = maxOf(sentBytes, end - maxBytes)
    return start until end
}

private const val SAMPLE_BYTES = AudioFormat.BITS_PER_SAMPLE / 8
private const val MS_PER_SECOND = 1_000

private fun msToBytes(ms: Long): Long {
    val bytes = ms * AudioFormat.BYTES_PER_SECOND / MS_PER_SECOND
    return bytes - bytes % SAMPLE_BYTES
}

/** Live chunks quieter than this hold no speech worth transcribing. */
const val LIVE_SILENCE_DB = -50f

/** True when 16-bit PCM [pcm] is too quiet to hold speech, so it is not sent for live transcription. */
fun isSilentPcm16(pcm: ByteArray): Boolean = pcm16Decibels(pcm) < LIVE_SILENCE_DB
