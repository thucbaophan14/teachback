package app.viva.api

import app.viva.model.Attempt
import app.viva.model.Classroom
import app.viva.model.CreateClassRequest
import app.viva.model.CreatedClassroom
import app.viva.model.ExtractKeyPointsRequest
import app.viva.model.FeedbackEntry
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.OverrideRequest
import app.viva.model.Topic
import app.viva.model.TopicSummary
import app.viva.model.Verdict
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put

/** [TeacherRepository] backed by the REST API (SPEC 7). [ApiHttp] adds the teacher token. */
class TeacherApiClient(private val http: ApiHttp) : TeacherRepository {
    override suspend fun createClass(name: String): CreatedClassroom =
        http.request { post(http.url("/classes")) { jsonBody(CreateClassRequest(name)) } }

    override suspend fun openClass(): Classroom = http.request { get(http.url("/teacher/class")) }

    override suspend fun teacherTopics(classId: String): List<Topic> =
        http.request { get(http.url("/classes/$classId/topics")) }

    override suspend fun extractKeyPoints(sourceText: String, language: Language): List<KeyPoint> = http.request {
        post(http.url("/topics/extract-key-points")) { jsonBody(ExtractKeyPointsRequest(sourceText, language)) }
    }

    override suspend fun createTopic(topic: Topic): Topic =
        http.request { post(http.url("/topics")) { jsonBody(topic) } }

    override suspend fun updateTopic(topic: Topic): Topic =
        http.request { put(http.url("/topics/${topic.id}")) { jsonBody(topic) } }

    override suspend fun publishTopic(topicId: String): Topic =
        http.request { post(http.url("/topics/$topicId/publish")) }
}

/** [ClassReviewRepository] backed by the REST API (SPEC 7). [ApiHttp] adds the teacher token. */
class ClassReviewApiClient(private val http: ApiHttp) : ClassReviewRepository {
    override suspend fun topicSummary(topicId: String): TopicSummary =
        http.request { get(http.url("/topics/$topicId/summary")) }

    override suspend fun attempt(attemptId: String): Attempt = http.request { get(http.url("/attempts/$attemptId")) }

    override suspend fun attemptAudio(attemptId: String): ByteArray =
        http.request { get(http.url("/attempts/$attemptId/audio")) }

    override suspend fun overridePoint(
        attemptId: String,
        keyPointId: String,
        verdict: Verdict?,
        note: String?,
    ): Attempt = http.request {
        patch(http.url("/attempts/$attemptId/points/$keyPointId")) { jsonBody(OverrideRequest(verdict, note)) }
    }

    override suspend fun topicFeedback(topicId: String): List<FeedbackEntry> =
        http.request { get(http.url("/topics/$topicId/feedback")) }
}
