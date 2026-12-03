package app.viva.student

import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Verdict
import app.viva.model.Verdict.COVERED
import app.viva.model.Verdict.INCORRECT
import app.viva.model.Verdict.MISSING
import app.viva.model.Verdict.NEEDS_REVIEW
import app.viva.model.Verdict.PARTIAL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProgressTest {
    private fun review(score: Int, vararg verdicts: Verdict) = Review(
        verdicts.mapIndexed { index, verdict -> PointResult("k${index + 1}", verdict, emptyList(), "") },
        emptyList(),
        "",
        score,
    )

    @Test
    fun comparesEachPointByCredit() {
        val progress = progressSince(
            review(38, MISSING, PARTIAL, COVERED, INCORRECT, MISSING),
            review(60, PARTIAL, COVERED, MISSING, MISSING, COVERED),
        )
        assertEquals(38, progress.previousScore)
        assertEquals(60, progress.currentScore)
        assertEquals(listOf(1, 2, 5), progress.better)
        assertEquals(listOf(3), progress.worse)
        assertEquals(listOf(4), progress.stillToFix)
        assertEquals(PointChange.BETTER, progress.changeOf("k2"))
    }

    @Test
    fun coveredTwiceIsKept() {
        val progress = progressSince(review(100, COVERED), review(100, COVERED))
        assertEquals(PointChange.KEPT, progress.changeOf("k1"))
        assertEquals(emptyList(), progress.stillToFix)
    }

    @Test
    fun pointsWaitingForTheTeacherOrNewPointsAreLeftOut() {
        val previous = review(50, NEEDS_REVIEW, COVERED)
        val current = review(50, COVERED, PARTIAL, MISSING)
        val progress = progressSince(previous, current)
        assertEquals(listOf("k2"), progress.points.map { it.keyPointId })
        assertEquals(listOf(2), progress.worse)
    }

    @Test
    fun teacherOverrideCounts() {
        val previous = review(0, MISSING)
        val current = review(0, MISSING).let {
            it.copy(pointResults = it.pointResults.map { point -> point.copy(teacherOverride = COVERED) })
        }
        assertEquals(listOf(1), progressSince(previous, current).better)
    }

    @Test
    fun previousAttemptIsTheLatestEarlierGradedOneAtTheSameTopic() {
        fun attempt(id: String, createdAt: Long, topic: String = "t1", status: AttemptStatus = AttemptStatus.DONE) =
            Attempt(id, topic, "s1", 30_000, status, review = review(0, MISSING), createdAt = createdAt)
        val current = attempt("a5", 5)
        val attempts = listOf(
            attempt("a1", 1),
            attempt("a2", 2),
            attempt("a3", 3, topic = "t2"),
            attempt("a4", 4, status = AttemptStatus.FAILED),
            current,
            attempt("a6", 6),
        )
        assertEquals("a2", previousAttempt(current, attempts)?.id)
        assertNull(previousAttempt(attempt("a1", 1), attempts))
    }

    @Test
    fun listsPointNumbers() {
        assertEquals("", pointList(emptyList()))
        assertEquals("point 2", pointList(listOf(2)))
        assertEquals("points 2 and 4", pointList(listOf(2, 4)))
        assertEquals("points 1, 2 and 4", pointList(listOf(1, 2, 4)))
    }
}
