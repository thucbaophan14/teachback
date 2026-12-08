package app.viva.data

import app.viva.audio.WavInfo
import app.viva.audio.isSilentPcm16
import app.viva.audio.nextLiveChunk
import app.viva.audio.pcmDurationMs
import app.viva.audio.wavOf

/**
 * A piece of a recording in progress, as a WAV file of its own, starting [startMs] into the recording.
 * A [silent] chunk holds no speech and is not worth sending.
 */
class LiveChunk(val wav: ByteArray, val startMs: Long, val silent: Boolean = false)

/** Reads new audio from a WAV file that the recorder is still writing, one [LiveChunk] at a time. */
class LiveChunkReader(
    private val files: RecordingFiles,
    private val path: String,
    private val minMs: Long = DEFAULT_MIN_MS,
    private val maxMs: Long = DEFAULT_MAX_MS,
) {
    private var dataOffset: Int? = null
    private var sentBytes = 0L

    /** The next chunk, or `null` while there is not enough new audio. */
    fun next(): LiveChunk? {
        val size = files.size(path) ?: 0
        val offset = if (size > 0) dataOffset(size) else null
        val range = offset?.let { nextLiveChunk(size - it, sentBytes, minMs, maxMs) }
        return if (offset == null || range == null) {
            null
        } else {
            val pcm = files.read(path, offset + range.first, range.last - range.first + 1)
            sentBytes = range.last + 1
            LiveChunk(wavOf(pcm), startMs = pcmDurationMs(range.first), silent = isSilentPcm16(pcm))
        }
    }

    private fun dataOffset(size: Long): Int? = dataOffset
        ?: WavInfo.dataOffset(files.read(path, 0, minOf(size, HEADER_PROBE_BYTES))).also { dataOffset = it }

    companion object {
        const val DEFAULT_MIN_MS = 4_000L
        const val DEFAULT_MAX_MS = 12_000L

        /** Enough for any WAV header, Apple's padded one included. */
        private const val HEADER_PROBE_BYTES = 8_192L
    }
}
