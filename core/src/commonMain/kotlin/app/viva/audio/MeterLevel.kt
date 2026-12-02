package app.viva.audio

/** Quietest level the meter shows; anything below reads as silence. */
const val METER_FLOOR_DB = -50f

/** Maps an average power in decibels (0 dB is the loudest) to a level meter value in 0..1. */
fun meterLevel(decibels: Float): Float =
    if (decibels.isNaN()) 0f else ((decibels - METER_FLOOR_DB) / -METER_FLOOR_DB).coerceIn(0f, 1f)
