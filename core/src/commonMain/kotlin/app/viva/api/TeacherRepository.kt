package app.viva.api

import app.viva.model.Attempt
import app.viva.model.CreatedClassroom
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.Topic
import app.viva.model.TopicSummary
import app.viva.model.Verdict

/** What the teacher screens need from the backend (SPEC 2.1, 2.3, 7). Calls send the teacher token. */
interface TeacherRepository {
    suspend fun createClass(name: String): CreatedClassroom

    /** All topics of the class, drafts included, with key points. */
    suspend fun teacherTopics(classId: String): List<Topic>

    /** Key points suggested by the AI for the teacher to edit (SPEC 8.1). */
    suspend fun extractKeyPoints(sourceText: String, language: Language): List<KeyPoint>

    /** Saves a new topic as a draft. The id of [topic] is ignored. */
    suspend fun createTopic(topic: Topic): Topic

    suspend fun updateTopic(topic: Topic): Topic

    suspend fun publishTopic(topicId: String): Topic

    suspend fun topicSummary(topicId: String): TopicSummary

    suspend fun attempt(attemptId: String): Attempt

    suspend fun attemptAudio(attemptId: String): ByteArray

    /** Sets or, with a `null` [verdict], removes the teacher's verdict for one key point. */
    suspend fun overridePoint(attemptId: String, keyPointId: String, verdict: Verdict?, note: String?): Attempt
}
