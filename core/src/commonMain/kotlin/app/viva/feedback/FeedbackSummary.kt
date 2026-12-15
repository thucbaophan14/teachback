package app.viva.feedback

import app.viva.model.FeedbackRating
import app.viva.model.FeedbackSubject
import app.viva.model.StudentFeedback
import kotlin.math.roundToInt

/** Longest written feedback, in characters. */
const val MAX_FEEDBACK_CHARS = 2_000

/** Longest voice note, in seconds. */
const val FEEDBACK_VOICE_LIMIT_SEC = 60

/** Shortest voice note worth keeping, in milliseconds. */
const val FEEDBACK_VOICE_MIN_MS = 1_000L

/** Why feedback cannot be sent, or `null` when it can. A rating is required; text and voice are optional. */
fun feedbackProblem(rating: FeedbackRating?, text: String): String? = when {
    rating == null -> "Choose an answer first."
    text.length > MAX_FEEDBACK_CHARS -> "Keep the feedback under $MAX_FEEDBACK_CHARS characters."
    else -> null
}

/** How many students answered yes, partly and no about one [FeedbackSubject]. */
data class RatingCounts(val yes: Int = 0, val partly: Int = 0, val no: Int = 0) {
    val total: Int get() = yes + partly + no

    /** Share of "yes" with "partly" counted as half, rounded; `null` before any feedback. */
    val satisfiedPercent: Int?
        get() = if (total == 0) null else ((yes + partly * HALF) * PERCENT / total).roundToInt()

    fun plus(rating: FeedbackRating): RatingCounts = when (rating) {
        FeedbackRating.YES -> copy(yes = yes + 1)
        FeedbackRating.PARTLY -> copy(partly = partly + 1)
        FeedbackRating.NO -> copy(no = no + 1)
    }

    private companion object {
        const val HALF = 0.5
        const val PERCENT = 100.0
    }
}

/**
 * Counts per subject, using only each student's latest feedback on each attempt and subject, so one
 * student sending the same feedback twice is not counted twice.
 */
fun feedbackCounts(feedback: List<StudentFeedback>): Map<FeedbackSubject, RatingCounts> = feedback
    .groupBy { Triple(it.studentId, it.attemptId, it.subject) }
    .values
    .map { sameTarget -> sameTarget.maxBy { it.createdAt } }
    .groupBy { it.subject }
    .mapValues { (_, latest) -> latest.fold(RatingCounts()) { counts, item -> counts.plus(item.rating) } }
