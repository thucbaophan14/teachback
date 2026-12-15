package app.viva.api

import app.viva.model.Attempt
import app.viva.model.Classroom
import app.viva.model.CreatedClassroom
import app.viva.model.FeedbackEntry
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.Topic
import app.viva.model.TopicSummary
import app.viva.model.Verdict

/** The teacher's class and topics (SPEC 2.1, 7). Calls send the teacher token. */
interface TeacherRepository {
    suspend fun createClass(name: String): CreatedClassroom

    /** The class that the current teacher key belongs to. */
    suspend fun openClass(): Classroom

    /** All topics of the class, drafts included, with key points. */
    suspend fun teacherTopics(classId: String): List<Topic>

    /** Key points suggested by the AI for the teacher to edit (SPEC 8.1). */
    suspend fun extractKeyPoints(sourceText: String, language: Language): List<KeyPoint>

    /** Saves a new topic as a draft. The id of [topic] is ignored. */
    suspend fun createTopic(topic: Topic): Topic

    suspend fun updateTopic(topic: Topic): Topic

    suspend fun publishTopic(topicId: String): Topic
}

/** Class results for the teacher: summary, attempts and overrides (SPEC 2.3, 7). */
interface ClassReviewRepository {
    suspend fun topicSummary(topicId: String): TopicSummary

    suspend fun attempt(attemptId: String): Attempt

    suspend fun attemptAudio(attemptId: String): ByteArray

    /** Sets or, with a `null` [verdict], removes the teacher's verdict for one key point. */
    suspend fun overridePoint(attemptId: String, keyPointId: String, verdict: Verdict?, note: String?): Attempt

    /** What students said about the grading and the AI tutor on this topic, newest first. */
    suspend fun topicFeedback(topicId: String): List<FeedbackEntry>
}
