package app.viva.grading

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LowConfidenceTest {
    @Test
    fun confidentSegment() {
        assertFalse(LowConfidence.isLowConfidence(avgLogprob = -0.3, noSpeechProb = 0.1))
        assertFalse(LowConfidence.isLowConfidence(avgLogprob = -1.0, noSpeechProb = 0.5))
    }

    @Test
    fun lowAverageLogprob() {
        assertTrue(LowConfidence.isLowConfidence(avgLogprob = -1.01, noSpeechProb = 0.0))
    }

    @Test
    fun highNoSpeechProbability() {
        assertTrue(LowConfidence.isLowConfidence(avgLogprob = 0.0, noSpeechProb = 0.51))
    }
}
