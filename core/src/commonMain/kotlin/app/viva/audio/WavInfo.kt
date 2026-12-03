// Byte offsets and sizes below are defined by the RIFF/WAVE file format. Naming each one would
// make the header layout harder to compare with the format description, so MagicNumber is off here.
@file:Suppress("MagicNumber")

package app.viva.audio

/** Required recording format on every platform (SPEC 3.2). */
object AudioFormat {
    const val SAMPLE_RATE = 16_000
    const val CHANNELS = 1
    const val BITS_PER_SAMPLE = 16
    const val BYTES_PER_SECOND = SAMPLE_RATE * CHANNELS * BITS_PER_SAMPLE / 8

    const val MAX_UPLOAD_BYTES = 25L * 1024 * 1024
    const val MIN_DURATION_MS = 20_000L

    /** Slack allowed above the topic time limit (SPEC 7). */
    const val TIME_LIMIT_SLACK_MS = 5_000L

    /** A follow-up answer is short (SPEC 6.2): up to 60 s, with a warning 15 s before the end. */
    const val FOLLOW_UP_LIMIT_SEC = 60
    const val FOLLOW_UP_WARN_AT_SEC = 45
}

/** Format and length of a PCM WAV file, read from its RIFF header. */
data class WavInfo(val sampleRate: Int, val channels: Int, val bitsPerSample: Int, val dataBytes: Long) {
    val durationMs: Long
        get() {
            val bytesPerSecond = sampleRate.toLong() * channels * (bitsPerSample / 8)
            return if (bytesPerSecond == 0L) 0 else dataBytes * 1_000 / bytesPerSecond
        }

    val isRequiredFormat: Boolean
        get() = sampleRate == AudioFormat.SAMPLE_RATE &&
            channels == AudioFormat.CHANNELS &&
            bitsPerSample == AudioFormat.BITS_PER_SAMPLE

    companion object {
        private const val PCM_FORMAT = 1

        /**
         * Parses the header of a PCM WAV file. Returns `null` when [bytes] is not a PCM WAV file.
         * Unknown chunks (for example `LIST` or Apple's `FLLR`) are skipped. When the data chunk
         * size is missing or larger than the file, the rest of the file is used.
         */
        fun parse(bytes: ByteArray): WavInfo? {
            val isRiffWave = bytes.size >= 12 && bytes.ascii(0) == "RIFF" && bytes.ascii(8) == "WAVE"
            return if (isRiffWave) readChunks(bytes) else null
        }

        /**
         * Byte offset where the samples start, or `null` when [header] (the first bytes of a WAV file,
         * possibly still being written) has no data chunk yet.
         */
        fun dataOffset(header: ByteArray): Int? {
            val isRiffWave = header.size >= 12 && header.ascii(0) == "RIFF" && header.ascii(8) == "WAVE"
            var offset = if (isRiffWave) 12 else header.size
            var found: Int? = null
            while (found == null && offset + 8 <= header.size) {
                val size = header.uInt32(offset + 4)
                if (header.ascii(offset) == "data") found = offset + 8
                offset += 8 + size.toInt() + (size % 2).toInt()
            }
            return found
        }

        private fun readChunks(bytes: ByteArray): WavInfo? {
            var format: WavInfo? = null
            var offset = 12
            while (offset + 8 <= bytes.size) {
                val id = bytes.ascii(offset)
                val size = bytes.uInt32(offset + 4)
                val body = offset + 8
                when {
                    id == "fmt " && size >= 16 && body + 16 <= bytes.size -> format = readFormat(bytes, body)

                    id == "data" -> {
                        val available = (bytes.size - body).toLong()
                        val dataBytes = if (size == 0L || size > available) available else size
                        return format?.copy(dataBytes = dataBytes)
                    }
                }
                // Chunks are padded to an even size.
                offset = body + size.toInt() + (size % 2).toInt()
            }
            return null
        }

        /** Reads a `fmt ` chunk body. Returns `null` for compressed (non-PCM) formats. */
        private fun readFormat(bytes: ByteArray, body: Int): WavInfo? = if (bytes.uInt16(body) != PCM_FORMAT) {
            null
        } else {
            WavInfo(
                sampleRate = bytes.uInt32(body + 4).toInt(),
                channels = bytes.uInt16(body + 2),
                bitsPerSample = bytes.uInt16(body + 14),
                dataBytes = 0,
            )
        }

        private fun ByteArray.ascii(at: Int): String =
            if (at + 4 <= size) (0 until 4).map { this[at + it].toInt().toChar() }.joinToString("") else ""

        private fun ByteArray.uInt16(at: Int): Int =
            (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)

        private fun ByteArray.uInt32(at: Int): Long = uInt16(at).toLong() or (uInt16(at + 2).toLong() shl 16)
    }
}

/** Builds a 44-byte PCM WAV header for [dataBytes] bytes of 16 kHz mono 16-bit audio. */
fun wavHeader(dataBytes: Long): ByteArray {
    val header = ByteArray(44)
    fun putAscii(at: Int, text: String) = text.forEachIndexed { i, c -> header[at + i] = c.code.toByte() }
    fun putInt(at: Int, value: Long, bytes: Int) = repeat(bytes) { i -> header[at + i] = (value shr (8 * i)).toByte() }
    putAscii(0, "RIFF")
    putInt(4, 36 + dataBytes, 4)
    putAscii(8, "WAVE")
    putAscii(12, "fmt ")
    putInt(16, 16, 4)
    putInt(20, PCM_FORMAT_TAG, 2)
    putInt(22, AudioFormat.CHANNELS.toLong(), 2)
    putInt(24, AudioFormat.SAMPLE_RATE.toLong(), 4)
    putInt(28, AudioFormat.BYTES_PER_SECOND.toLong(), 4)
    putInt(32, (AudioFormat.CHANNELS * AudioFormat.BITS_PER_SAMPLE / 8).toLong(), 2)
    putInt(34, AudioFormat.BITS_PER_SAMPLE.toLong(), 2)
    putAscii(36, "data")
    putInt(40, dataBytes, 4)
    return header
}

private const val PCM_FORMAT_TAG = 1L

/** A complete WAV file around raw 16 kHz mono 16-bit samples. */
fun wavOf(pcm: ByteArray): ByteArray = wavHeader(pcm.size.toLong()) + pcm

/** Length of [bytes] bytes of samples in the required format, in milliseconds. */
fun pcmDurationMs(bytes: Long): Long = bytes * 1_000 / AudioFormat.BYTES_PER_SECOND
