package app.viva.model

import kotlinx.serialization.Serializable

// Student feedback on the grading and on the AI tutor, so the teacher can see whether the AI works well.

/** What the feedback is about. */
@Serializable
enum class FeedbackSubject {
    /** The score and the verdicts on the result screen. */
    GRADING,

    /** The answers of the "Ask AI" tutor. */
    TUTOR,
}

/** The student's answer to "Was your result fair?" or "Were the AI's answers helpful?". */
@Serializable
enum class FeedbackRating { YES, PARTLY, NO }

/**
 * The JSON part of `POST /attempts/{id}/feedback`. A voice note, if any, is sent as the multipart
 * [ApiPaths.PART_AUDIO] part next to it.
 */
@Serializable
data class SendFeedbackRequest(
    val studentId: String,
    val subject: FeedbackSubject,
    val rating: FeedbackRating,
    val text: String = "",
)

@Serializable
data class StudentFeedback(
    val id: String,
    val attemptId: String,
    val topicId: String,
    val studentId: String,
    val subject: FeedbackSubject,
    val rating: FeedbackRating,
    val text: String,
    val hasVoice: Boolean = false,
    /** What the voice note says; `null` without a voice note or when it was not transcribed (mock mode). */
    val voiceTranscript: String? = null,
    val createdAt: Long,
)

/** One feedback for the teacher, with the student's name and, for the tutor, the chat it rates. */
@Serializable
data class FeedbackEntry(
    val feedback: StudentFeedback,
    val displayName: String,
    /** The last tutor messages on that attempt before the feedback was sent, oldest first. */
    val tutorMessages: List<TutorMessage> = emptyList(),
)
