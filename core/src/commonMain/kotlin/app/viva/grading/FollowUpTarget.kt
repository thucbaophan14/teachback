package app.viva.grading

import app.viva.model.FollowUp
import app.viva.model.Review
import app.viva.model.Topic

/**
 * What a follow-up question targets, written out for the follow-up grading prompt (SPEC 8.4):
 * the key point with the verdict it had, or the analogy and where it breaks, or the topic as a whole.
 */
fun followUpTarget(followUp: FollowUp, topic: Topic, review: Review): String {
    val point = topic.keyPoints.firstOrNull { it.id == followUp.targetKeyPointId }
    val analogy = followUp.targetAnalogyIndex?.let(review.analogies::getOrNull)
    return when {
        point != null -> buildString {
            append("Key point [${point.id}]: ${point.statement}")
            review.pointResults.firstOrNull { it.keyPointId == point.id }?.let { result ->
                append("\nVerdict on the first explanation: ${result.effectiveVerdict}. ${result.feedback}")
            }
        }

        analogy != null -> buildString {
            append("The student's analogy: \"${analogy.quote}\"")
            analogy.breaksDownAt?.let { append("\nWhere it breaks down: $it") }
            analogy.revealedMisconception?.let { append("\nMisconception it revealed: $it") }
        }

        else -> "The topic \"${topic.title}\" as a whole."
    }
}
