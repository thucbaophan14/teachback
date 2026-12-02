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
}
