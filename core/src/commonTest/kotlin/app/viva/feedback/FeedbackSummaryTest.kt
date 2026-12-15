package app.viva.feedback

import app.viva.model.FeedbackRating
import app.viva.model.FeedbackSubject
import app.viva.model.StudentFeedback
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FeedbackSummaryTest {
    private fun feedback(
        rating: FeedbackRating,
        subject: FeedbackSubject = FeedbackSubject.GRADING,
        studentId: String = "st1",
        attemptId: String = "a1",
        createdAt: Long = 0,
    ) = StudentFeedback(
        id = "f$createdAt$studentId$attemptId",
        attemptId = attemptId,
        topicId = "t1",
        studentId = studentId,
        subject = subject,
        rating = rating,
        text = "",
        createdAt = createdAt,
    )

    @Test
    fun aRatingIsRequiredAndTextIsLimited() {
        assertNotNull(feedbackProblem(null, "The AI was wrong."))
        assertNotNull(feedbackProblem(FeedbackRating.NO, "a".repeat(MAX_FEEDBACK_CHARS + 1)))
        assertNull(feedbackProblem(FeedbackRating.YES, ""))
        assertNull(feedbackProblem(FeedbackRating.PARTLY, "a".repeat(MAX_FEEDBACK_CHARS)))
    }

    @Test
    fun satisfiedCountsPartlyAsHalf() {
        assertNull(RatingCounts().satisfiedPercent)
        assertEquals(50, RatingCounts(yes = 1, partly = 0, no = 1).satisfiedPercent)
        // (2 + 0.5) / 4.
        assertEquals(63, RatingCounts(yes = 2, partly = 1, no = 1).satisfiedPercent)
        assertEquals(4, RatingCounts(yes = 2, partly = 1, no = 1).total)
    }

    @Test
    fun countsAreKeptPerSubject() {
        val counts = feedbackCounts(
            listOf(
                feedback(FeedbackRating.YES, studentId = "st1"),
                feedback(FeedbackRating.NO, studentId = "st2"),
                feedback(FeedbackRating.PARTLY, subject = FeedbackSubject.TUTOR),
            ),
        )
        assertEquals(RatingCounts(yes = 1, no = 1), counts[FeedbackSubject.GRADING])
        assertEquals(RatingCounts(partly = 1), counts[FeedbackSubject.TUTOR])
    }

    @Test
    fun onlyTheLatestFeedbackOnTheSameAttemptCounts() {
        val counts = feedbackCounts(
            listOf(
                feedback(FeedbackRating.NO, createdAt = 1),
                feedback(FeedbackRating.YES, createdAt = 2),
                feedback(FeedbackRating.NO, attemptId = "a2", createdAt = 3),
            ),
        )
        assertEquals(RatingCounts(yes = 1, no = 1), counts[FeedbackSubject.GRADING])
    }
}
