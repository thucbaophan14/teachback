package app.viva.grading

import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Verdict
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ScoreTest {
    private fun point(verdict: Verdict, override: Verdict? = null) = PointResult(
        keyPointId = "k",
        verdict = verdict,
        evidence = emptyList(),
        feedback = "",
        teacherOverride = override,
    )

    @Test
    fun creditPerVerdict() {
        assertEquals(1.0, Score.credit(Verdict.COVERED))
        assertEquals(0.5, Score.credit(Verdict.PARTIAL))
        assertEquals(0.0, Score.credit(Verdict.MISSING))
        assertEquals(0.0, Score.credit(Verdict.INCORRECT))
        assertNull(Score.credit(Verdict.NEEDS_REVIEW))
    }

    @Test
    fun mixedVerdictsAreAveragedAndRounded() {
        val results = listOf(
            point(Verdict.COVERED),
            point(Verdict.PARTIAL),
            point(Verdict.MISSING),
        )
        // 1.5 / 3 = 50 %
        assertEquals(50, Score.percent(results))
        // 2.5 / 3 = 83.33 % -> 83
        assertEquals(83, Score.percent(listOf(point(Verdict.COVERED), point(Verdict.COVERED), point(Verdict.PARTIAL))))
    }

    @Test
    fun roundsToNearestInteger() {
        val missing = point(Verdict.MISSING)
        // 0.5 / 3 = 16.67 % -> 17
        assertEquals(17, Score.percent(listOf(point(Verdict.PARTIAL), missing, missing)))
        // 0.5 / 4 = 12.5 % -> 13
        assertEquals(13, Score.percent(listOf(point(Verdict.PARTIAL), missing, missing, missing)))
    }

    @Test
    fun needsReviewIsExcludedFromNumeratorAndDenominator() {
        val results = listOf(point(Verdict.COVERED), point(Verdict.NEEDS_REVIEW))
        assertEquals(100, Score.percent(results))
    }

    @Test
    fun noCountedPointsGivesZero() {
        assertEquals(0, Score.percent(emptyList()))
        assertEquals(0, Score.percent(listOf(point(Verdict.NEEDS_REVIEW))))
    }

    @Test
    fun teacherOverrideReplacesAiVerdict() {
        assertEquals(100, Score.percent(listOf(point(Verdict.INCORRECT, override = Verdict.COVERED))))
        assertEquals(0, Score.percent(listOf(point(Verdict.COVERED, override = Verdict.MISSING))))
        // An override resolves NEEDS_REVIEW, so the point is counted again.
        assertEquals(
            50,
            Score.percent(listOf(point(Verdict.COVERED), point(Verdict.NEEDS_REVIEW, override = Verdict.MISSING))),
        )
    }

    @Test
    fun withComputedScoreIgnoresTheStoredValue() {
        val review = Review(
            pointResults = listOf(point(Verdict.COVERED), point(Verdict.MISSING)),
            analogies = emptyList(),
            summary = "",
            scorePercent = 99,
        )
        assertEquals(50, review.withComputedScore().scorePercent)
    }
}
