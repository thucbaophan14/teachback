package app.viva.server.ai

import app.viva.model.Attempt
import app.viva.model.Review
import app.viva.model.Topic
import app.viva.model.Transcript
import app.viva.model.TutorMessage
import app.viva.model.VivaJson

/**
 * The longest tutor answer in output tokens, thinking included. It bounds what one question can cost,
 * so the per-student daily limit is checked before the call.
 */
const val TUTOR_MAX_OUTPUT_TOKENS = 4_000L

/** Everything sent to the model for one question: instructions with the attempt, earlier turns, the question. */
class TutorPrompt(val topicTitle: String, val system: String, val history: List<TutorMessage>, val question: String) {
    /** Characters of the whole prompt, for the worst case cost. */
    val chars: Int get() = system.length + history.sumOf { it.text.length } + question.length
}

/**
 * What the model answered and the tokens it used. [text] is blank when there is no usable answer
 * (for example a refusal); the tokens are billed all the same.
 */
class TutorAnswer(val text: String, val inputTokens: Long, val outputTokens: Long)

/** Answers a student's written questions about a graded attempt (Claude in live mode). */
fun interface Tutor {
    suspend fun answer(prompt: TutorPrompt): TutorAnswer
}

/** The tutor's instructions for [attempt] of [topic]; [focusKeyPointId] is the point the student asks about. */
fun tutorPrompt(
    topic: Topic,
    attempt: Attempt,
    focusKeyPointId: String?,
    history: List<TutorMessage>,
    question: String,
): TutorPrompt {
    val focusNumber = topic.keyPoints.indexOfFirst { it.id == focusKeyPointId } + 1
    val system = Prompts.render(
        Prompts.template(TUTOR_TEMPLATE),
        mapOf(
            "title" to topic.title,
            "language" to topic.language.promptName(),
            "keyPoints" to topic.keyPoints.withIndex().joinToString("\n") { (index, point) ->
                "Point ${index + 1} ${formatKeyPoints(listOf(point))}"
            },
            "segments" to formatSegments(attempt.transcript ?: Transcript(emptyList())),
            "reviewJson" to attempt.review?.let { VivaJson.encodeToString(Review.serializer(), it) }.orEmpty(),
            "followUp" to attempt.followUp?.question.orEmpty().ifBlank { "none" },
            "focus" to if (focusNumber > 0) "The student is asking about point $focusNumber.\n" else "",
        ),
    )
    return TutorPrompt(topic.title, system, history, question)
}

private const val TUTOR_TEMPLATE = "tutor"
