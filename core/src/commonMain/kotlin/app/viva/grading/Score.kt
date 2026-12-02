package app.viva.grading

import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Verdict
import kotlin.math.roundToInt

/**
 * Score rules (SPEC 5.1):
 * COVERED = 1, PARTIAL = 0.5, MISSING and INCORRECT = 0.
 * NEEDS_REVIEW is left out of both the sum and the count until a teacher resolves it.
 * A teacher override replaces the AI verdict. Analogies never change the score.
 */
object Score {
    private const val FULL_CREDIT = 1.0
    private const val HALF_CREDIT = 0.5
    private const val PERCENT = 100

    /** Credit for one verdict, or `null` when the verdict is not counted. */
    fun credit(verdict: Verdict): Double? = when (verdict) {
        Verdict.COVERED -> FULL_CREDIT
        Verdict.PARTIAL -> HALF_CREDIT
        Verdict.MISSING, Verdict.INCORRECT -> 0.0
        Verdict.NEEDS_REVIEW -> null
    }

    fun percent(results: List<PointResult>): Int {
        val credits = results.mapNotNull { credit(it.effectiveVerdict) }
        if (credits.isEmpty()) return 0
        return (PERCENT * credits.sum() / credits.size).roundToInt()
    }
}

/** Returns this review with [Review.scorePercent] recomputed from its point results. */
fun Review.withComputedScore(): Review = copy(scorePercent = Score.percent(pointResults))
