package app.viva.grading

import app.viva.model.KeyPoint
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Verdict
import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewAlignmentTest {
    private val keyPoints = listOf(KeyPoint("k1", "a"), KeyPoint("k2", "b"), KeyPoint("k3", "c"))

    private fun result(id: String, verdict: Verdict, feedback: String = "") =
        PointResult(id, verdict, evidence = emptyList(), feedback = feedback)

    private fun review(vararg results: PointResult) = Review(results.toList(), emptyList(), "summary")

    @Test
    fun ordersResultsLikeTheTopic() {
        val aligned = review(
            result("k3", Verdict.MISSING),
            result("k1", Verdict.COVERED),
            result("k2", Verdict.PARTIAL),
        )
            .alignedTo(keyPoints, "unchecked")
        assertEquals(listOf("k1", "k2", "k3"), aligned.pointResults.map { it.keyPointId })
    }

    @Test
    fun skippedPointNeedsReview() {
        val aligned = review(result("k1", Verdict.COVERED)).alignedTo(keyPoints, "Your teacher will check this point.")
        val skipped = aligned.pointResults.last()
        assertEquals(Verdict.NEEDS_REVIEW, skipped.verdict)
        assertEquals("Your teacher will check this point.", skipped.feedback)
    }

    @Test
    fun dropsUnknownAndDuplicateResults() {
        val aligned = review(
            result("k1", Verdict.COVERED, "first"),
            result("k1", Verdict.INCORRECT, "second"),
            result("k9", Verdict.COVERED),
            result("k2", Verdict.PARTIAL),
            result("k3", Verdict.MISSING),
        ).alignedTo(keyPoints, "unchecked")
        assertEquals(3, aligned.pointResults.size)
        assertEquals("first", aligned.pointResults.first().feedback)
    }

    @Test
    fun keepsSummaryAndAnalogies() {
        val aligned = review(result("k1", Verdict.COVERED)).alignedTo(keyPoints, "unchecked")
        assertEquals("summary", aligned.summary)
    }
}
