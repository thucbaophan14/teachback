package app.viva.demo

import app.viva.grading.EvidenceValidator
import app.viva.grading.alignedTo
import app.viva.grading.withComputedScore
import app.viva.model.FollowUp
import app.viva.model.FollowUpGrade
import app.viva.model.Review
import app.viva.model.Student
import app.viva.model.Topic
import app.viva.model.Transcript
import app.viva.model.Verdict
import kotlinx.serialization.Serializable

/** One bundled demo topic with a prepared result (SPEC 10). */
@Serializable
data class DemoTopic(
    val topic: Topic,
    val transcript: Transcript,
    val review: Review,
    val followUp: FollowUp,
    /** The prepared grade shown for any follow-up answer. */
    val followUpAnswer: FollowUpGrade,
) {
    /**
     * The review as the live pipeline would store it: aligned to the key points, evidence checked
     * against the transcript and the score computed by shared code. The bundled JSON has no score.
     */
    fun preparedReview(): Review =
        EvidenceValidator.validate(review.alignedTo(topic.keyPoints, UNCHECKED_FEEDBACK), transcript)

    /**
     * The result shown for a second or later try, so demo mode can show progress (SPEC 5.8): the point the
     * follow-up question targets (or else the first point not covered) is one step better, score recomputed.
     */
    fun retryReview(): Review {
        val prepared = preparedReview()
        val target = followUp.targetKeyPointId?.takeIf { id -> prepared.pointResults.any { it.keyPointId == id } }
            ?: prepared.pointResults.firstOrNull { it.verdict != Verdict.COVERED }?.keyPointId
        val results = prepared.pointResults.map { result ->
            if (result.keyPointId != target || result.verdict == Verdict.COVERED) {
                result
            } else {
                val better = if (result.verdict == Verdict.PARTIAL) Verdict.COVERED else Verdict.PARTIAL
                result.copy(
                    verdict = better,
                    feedback = if (better == Verdict.COVERED) RETRY_COVERED else RETRY_PARTIAL,
                    evidenceRejected = false,
                )
            }
        }
        return prepared.copy(pointResults = results).withComputedScore()
    }
}

private const val UNCHECKED_FEEDBACK = "This point was not checked."
private const val RETRY_PARTIAL = "Better than last time: you now bring this up. Say it more precisely to cover it."
private const val RETRY_COVERED = "Better than last time: you now explain this point fully."

/** The student used in demo mode; there is no class to join. */
val DemoStudent = Student(id = "demo-student", classId = "demo-class", displayName = "Demo student")
