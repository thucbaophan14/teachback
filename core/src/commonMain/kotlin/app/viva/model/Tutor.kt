package app.viva.model

import kotlinx.serialization.Serializable

// The "Ask AI" tutor: after a result, the student asks follow-up questions about the topic in writing.

@Serializable
enum class TutorRole { STUDENT, TUTOR }

@Serializable
data class TutorMessage(val role: TutorRole, val text: String)

/**
 * Body of `POST /attempts/{id}/ask`. [history] is the conversation so far, oldest first, without
 * [question]. [keyPointId] is set when the student asks about one key point of the result.
 */
@Serializable
data class AskTutorRequest(
    val studentId: String,
    val question: String,
    val history: List<TutorMessage> = emptyList(),
    val keyPointId: String? = null,
)

@Serializable
data class TutorReply(val answer: String)
