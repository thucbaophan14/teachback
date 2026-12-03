package app.viva.demo

import app.viva.grading.EvidenceValidator
import app.viva.grading.alignedTo
import app.viva.model.FollowUp
import app.viva.model.FollowUpGrade
import app.viva.model.Review
import app.viva.model.Student
import app.viva.model.Topic
import app.viva.model.Transcript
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
}

private const val UNCHECKED_FEEDBACK = "This point was not checked."

/** The student used in demo mode; there is no class to join. */
val DemoStudent = Student(id = "demo-student", classId = "demo-class", displayName = "Demo student")
