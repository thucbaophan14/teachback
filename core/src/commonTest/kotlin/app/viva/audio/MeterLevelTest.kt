package app.viva.audio

import kotlin.test.Test
import kotlin.test.assertEquals

class MeterLevelTest {
    @Test
    fun loudestIsFull() = assertEquals(1f, meterLevel(0f))

    @Test
    fun floorAndBelowAreSilent() {
        assertEquals(0f, meterLevel(METER_FLOOR_DB))
        assertEquals(0f, meterLevel(-160f))
        assertEquals(0f, meterLevel(Float.NaN))
    }

    @Test
    fun halfwayIsHalf() = assertEquals(0.5f, meterLevel(METER_FLOOR_DB / 2))

    @Test
    fun aboveZeroIsClamped() = assertEquals(1f, meterLevel(3f))

    @Test
    fun silenceIsMinusInfinityAndShowsNothing() {
        val silence = ByteArray(320)
        assertEquals(Float.NEGATIVE_INFINITY, pcm16Decibels(silence))
        assertEquals(0f, meterLevel(pcm16Decibels(silence)))
    }

    @Test
    fun fullScaleSquareWaveIsZeroDecibels() {
        // Every sample is -32768: little-endian 0x00 0x80.
        val loud = ByteArray(320) { if (it % 2 == 0) 0 else Byte.MIN_VALUE }
        assertEquals(0f, pcm16Decibels(loud), absoluteTolerance = 0.01f)
    }

    @Test
    fun halfAmplitudeIsAboutMinusSixDecibels() {
        // 16384 = 0x4000, little-endian 0x00 0x40.
        val half = ByteArray(320) { if (it % 2 == 0) 0 else 0x40 }
        assertEquals(-6.02f, pcm16Decibels(half), absoluteTolerance = 0.01f)
    }

    @Test
    fun onlyTheGivenLengthIsRead() {
        val bytes = ByteArray(8) { if (it < 4) 0 else Byte.MIN_VALUE }
        assertEquals(Float.NEGATIVE_INFINITY, pcm16Decibels(bytes, length = 4))
    }

    @Test
    fun emptyBufferIsSilent() = assertEquals(Float.NEGATIVE_INFINITY, pcm16Decibels(ByteArray(0)))
}
