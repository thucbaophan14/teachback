package app.viva.audio

import kotlin.math.log10
import kotlin.math.sqrt

/** Quietest level the meter shows; anything below reads as silence. */
const val METER_FLOOR_DB = -50f

/** Maps an average power in decibels (0 dB is the loudest) to a level meter value in 0..1. */
fun meterLevel(decibels: Float): Float = if (decibels.isNaN() ||
    decibels == Float.NEGATIVE_INFINITY
) {
    0f
} else {
    ((decibels - METER_FLOOR_DB) / -METER_FLOOR_DB).coerceIn(0f, 1f)
}

/**
 * Average power of 16-bit little-endian PCM samples in decibels (0 dB is full scale).
 * Returns [Float.NEGATIVE_INFINITY] for silence or an empty buffer.
 */
fun pcm16Decibels(bytes: ByteArray, length: Int = bytes.size): Float {
    val sampleCount = length / BYTES_PER_SAMPLE
    if (sampleCount == 0) return Float.NEGATIVE_INFINITY
    var sumOfSquares = 0.0
    for (i in 0 until sampleCount) {
        val low = bytes[i * BYTES_PER_SAMPLE].toInt() and BYTE_MASK
        val high = bytes[i * BYTES_PER_SAMPLE + 1].toInt()
        val sample = (high shl Byte.SIZE_BITS) or low
        sumOfSquares += sample.toDouble() * sample
    }
    val rms = sqrt(sumOfSquares / sampleCount) / FULL_SCALE
    return (DECIBELS_PER_DECADE * log10(rms)).toFloat()
}

private const val BYTES_PER_SAMPLE = 2
private const val BYTE_MASK = 0xFF
private const val FULL_SCALE = 32_768.0
private const val DECIBELS_PER_DECADE = 20.0
