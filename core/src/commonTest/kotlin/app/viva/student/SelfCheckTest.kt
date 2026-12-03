package app.viva.student

import kotlin.test.Test
import kotlin.test.assertEquals

class SelfCheckTest {
    @Test
    fun scoreInsideTheRangeOrCloseToItIsOnTarget() {
        assertEquals(Calibration.ON_TARGET, calibrate(SelfEstimate.MOST, 70))
        assertEquals(Calibration.ON_TARGET, calibrate(SelfEstimate.MOST, 50))
        assertEquals(Calibration.ON_TARGET, calibrate(SelfEstimate.MOST, 90))
    }

    @Test
    fun scoreFarBelowTheGuessIsOverestimated() {
        assertEquals(Calibration.OVERESTIMATED, calibrate(SelfEstimate.MOST, 49))
        assertEquals(Calibration.OVERESTIMATED, calibrate(SelfEstimate.ALMOST_ALL, 38))
    }

    @Test
    fun scoreFarAboveTheGuessIsUnderestimated() {
        assertEquals(Calibration.UNDERESTIMATED, calibrate(SelfEstimate.SOME, 51))
        assertEquals(Calibration.ON_TARGET, calibrate(SelfEstimate.ALMOST_ALL, 100))
        assertEquals(Calibration.ON_TARGET, calibrate(SelfEstimate.ALMOST_NONE, 0))
    }

    @Test
    fun rangesCoverZeroToHundredWithoutGaps() {
        val ranges = SelfEstimate.entries
        assertEquals(0, ranges.first().lowPercent)
        assertEquals(100, ranges.last().highPercent)
        ranges.zipWithNext().forEach { (a, b) -> assertEquals(a.highPercent, b.lowPercent) }
    }
}
