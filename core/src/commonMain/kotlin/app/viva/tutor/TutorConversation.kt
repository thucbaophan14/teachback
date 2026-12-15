package app.viva.tutor

import app.viva.model.TutorMessage
import app.viva.model.TutorRole

/** Longest question a student can send, in characters. */
const val MAX_QUESTION_CHARS = 1_000

/** Messages of earlier turns sent with a question, so long chats do not grow the cost of every call. */
const val MAX_HISTORY_MESSAGES = 10

/** Why a question cannot be sent, or `null` when it can. */
fun questionProblem(question: String): String? = when {
    question.isBlank() -> "Write a question first."
    question.length > MAX_QUESTION_CHARS -> "Keep the question under $MAX_QUESTION_CHARS characters."
    else -> null
}

/**
 * The last [max] messages of [history], starting with a student message, with blank messages removed,
 * so the model always sees whole turns.
 */
fun recentHistory(history: List<TutorMessage>, max: Int = MAX_HISTORY_MESSAGES): List<TutorMessage> =
    history.filter { it.text.isNotBlank() }.takeLast(max).dropWhile { it.role != TutorRole.STUDENT }
