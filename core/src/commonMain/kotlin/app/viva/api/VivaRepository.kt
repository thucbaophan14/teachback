package app.viva.api

import app.viva.model.Attempt
import app.viva.model.HealthResponse
import app.viva.model.Student
import app.viva.model.TopicForStudent

/**
 * Everything the student screens need from the backend. The network client implements it, and
 * so does the demo mode (SPEC 10) with bundled data, so screens never know which one they use.
 */
interface VivaRepository {
    suspend fun health(): HealthResponse

    suspend fun joinClass(joinCode: String, displayName: String): Student

    /** Published topics of a class, without key points or source text. */
    suspend fun studentTopics(classId: String): List<TopicForStudent>

    /** Uploads a WAV recording and returns the new attempt (status UPLOADED). */
    suspend fun uploadAttempt(topicId: String, studentId: String, wav: ByteArray): Attempt

    suspend fun attempt(attemptId: String): Attempt

    /** The WAV recording of an attempt. */
    suspend fun attemptAudio(attemptId: String): ByteArray

    suspend fun studentAttempts(studentId: String): List<Attempt>

    /**
     * Transcribes a short WAV chunk of a recording in progress that starts [startMs] into it, so the
     * outline cursor can follow the student (best effort: callers ignore failures).
     */
    suspend fun liveTranscript(topicId: String, wav: ByteArray, startMs: Long): String

    /** Uploads a spoken answer to the attempt's follow-up question; returns the attempt with the answer graded. */
    suspend fun answerFollowUp(attemptId: String, wav: ByteArray): Attempt
}

/** A request failed. [message] is readable and can be shown to the user as it is. */
class VivaApiException(message: String, val statusCode: Int? = null, cause: Throwable? = null) :
    Exception(message, cause)
