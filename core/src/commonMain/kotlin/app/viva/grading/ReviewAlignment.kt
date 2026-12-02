package app.viva.grading

import app.viva.model.KeyPoint
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Verdict

/**
 * Makes a model's review match the topic: exactly one result per key point, in topic order.
 * Results for unknown key points are dropped, and only the first result per key point is kept.
 * A key point the model skipped becomes NEEDS_REVIEW with [uncheckedFeedback], so it does not
 * count against the student (SPEC 5.1) and the teacher sees it.
 */
fun Review.alignedTo(keyPoints: List<KeyPoint>, uncheckedFeedback: String): Review {
    val byId = pointResults.groupBy { it.keyPointId }.mapValues { (_, results) -> results.first() }
    return copy(
        pointResults = keyPoints.map { keyPoint ->
            byId[keyPoint.id] ?: PointResult(
                keyPointId = keyPoint.id,
                verdict = Verdict.NEEDS_REVIEW,
                evidence = emptyList(),
                feedback = uncheckedFeedback,
            )
        },
    )
}
