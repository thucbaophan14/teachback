package app.viva.teacher

import app.viva.grading.withComputedScore
import app.viva.model.Attempt
import app.viva.model.Verdict

/**
 * The attempt with the teacher's verdict for one key point, score recomputed (SPEC 5.1).
 * A `null` [verdict] removes the override, so the AI verdict counts again.
 * Returns `null` when the attempt has no result or no such key point.
 */
fun Attempt.withOverride(keyPointId: String, verdict: Verdict?, note: String?): Attempt? =
    review?.takeIf { review -> review.pointResults.any { it.keyPointId == keyPointId } }?.let { review ->
        val results = review.pointResults.map { result ->
            if (result.keyPointId != keyPointId) {
                result
            } else {
                result.copy(teacherOverride = verdict, teacherNote = note?.trim()?.takeIf { it.isNotEmpty() })
            }
        }
        copy(review = review.copy(pointResults = results).withComputedScore())
    }
