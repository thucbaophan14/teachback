package app.viva.api

import app.viva.model.ApiPaths
import app.viva.model.AskTutorRequest
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.ErrorResponse
import app.viva.model.FeedbackEntry
import app.viva.model.FeedbackRating
import app.viva.model.FeedbackSubject
import app.viva.model.SendFeedbackRequest
import app.viva.model.Student
import app.viva.model.StudentFeedback
import app.viva.model.TutorReply
import app.viva.model.Verdict
import app.viva.model.VivaJson
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class VivaApiClientTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val requests = mutableListOf<HttpRequestData>()

    private fun http(token: String?, handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        ApiHttp(
            MockEngine { request ->
                requests += request
                handler(request)
            },
            serverUrl = { "http://server:8080/" },
            teacherToken = { token },
        )

    private fun client(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        VivaApiClient(http(token = null, handler))

    private fun teacher(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        TeacherApiClient(http(token = "secret", handler))

    private fun review(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        ClassReviewApiClient(http(token = "secret", handler))

    private inline fun <reified T> MockRequestHandleScope.json(body: T, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(VivaJson.encodeToString(body), status, jsonHeaders)

    @Test
    fun joinPostsToTheVersionedPath() = runTest {
        val student = Student(id = "st1", classId = "c1", displayName = "An")
        val result = client { json(student) }.joinClass("PHYS26", "An")

        assertEquals(student, result)
        assertEquals(HttpMethod.Post, requests.single().method)
        assertEquals("http://server:8080/api/v1/classes/join", requests.single().url.toString())
    }

    @Test
    fun uploadSendsAMultipartBody() = runTest {
        val attempt = Attempt("a1", "t1", "st1", 30_000, AttemptStatus.UPLOADED, createdAt = 1)
        val result = client { json(attempt) }.uploadAttempt("t1", "st1", byteArrayOf(1, 2, 3))

        assertEquals(attempt, result)
        val contentType = requests.single().body.contentType.toString()
        assertTrue(contentType.startsWith("multipart/form-data"), contentType)
    }

    @Test
    fun serverErrorMessageIsPassedOn() = runTest {
        val api = client { json(ErrorResponse("The recording is too short."), HttpStatusCode.BadRequest) }

        val error = assertFailsWith<VivaApiException> { api.attempt("a1") }
        assertEquals("The recording is too short.", error.message)
        assertEquals(400, error.statusCode)
    }

    @Test
    fun askTutorPostsTheQuestionAsJson() = runTest {
        val reply = client { json(TutorReply("Because current needs a closed loop.")) }
            .askTutor("a1", AskTutorRequest(studentId = "st1", question = "Why?", keyPointId = "k2"))

        assertEquals("Because current needs a closed loop.", reply.answer)
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("http://server:8080/api/v1/attempts/a1/ask", request.url.toString())
    }

    @Test
    fun feedbackIsAMultipartUploadAndTheTeacherReadsItBack() = runTest {
        val feedback =
            StudentFeedback("f1", "a1", "t1", "st1", FeedbackSubject.TUTOR, FeedbackRating.NO, "", createdAt = 0)
        val request = SendFeedbackRequest("st1", FeedbackSubject.TUTOR, FeedbackRating.NO)

        client { json(feedback) }.sendFeedback("a1", request, voice = byteArrayOf(1, 2))
        assertEquals("http://server:8080/api/v1/attempts/a1/feedback", requests.last().url.toString())
        assertTrue(requests.last().body.contentType.toString().startsWith("multipart/form-data"))

        val entries = review { json(listOf(FeedbackEntry(feedback, "An"))) }.topicFeedback("t1")
        assertEquals("An", entries.single().displayName)
        assertEquals("http://server:8080/api/v1/topics/t1/feedback", requests.last().url.toString())
        assertEquals("secret", requests.last().headers[ApiPaths.TEACHER_TOKEN_HEADER])
    }

    @Test
    fun tutorLimitIsReportedWithItsStatus() = runTest {
        val api = client { json(ErrorResponse("Come back tomorrow."), HttpStatusCode.TooManyRequests) }

        val error = assertFailsWith<VivaApiException> { api.askTutor("a1", AskTutorRequest("st1", "Why?")) }
        assertEquals(429, error.statusCode)
    }

    @Test
    fun errorWithoutBodyStillHasAMessage() = runTest {
        val error = assertFailsWith<VivaApiException> {
            client { respond("", HttpStatusCode.InternalServerError) }.attempt("a1")
        }
        assertEquals("The server answered with an error (500).", error.message)
    }

    @Test
    fun networkFailureBecomesAReadableError() = runTest {
        val error = assertFailsWith<VivaApiException> {
            client { throw IOException("connection refused") }.health()
        }
        assertTrue(error.message.orEmpty().startsWith("Cannot reach the server"))
    }

    @Test
    fun audioIsReturnedAsBytes() = runTest {
        val bytes = client { respond(byteArrayOf(9, 8, 7), HttpStatusCode.OK) }.attemptAudio("a1")
        assertEquals(listOf<Byte>(9, 8, 7), bytes.toList())
        assertEquals("http://server:8080/api/v1/attempts/a1/audio", requests.single().url.toString())
    }

    @Test
    fun teacherTokenIsSentWhenSet() = runTest {
        val api = teacher { respond("{\"message\": \"x\"}", HttpStatusCode.BadRequest, jsonHeaders) }
        assertFailsWith<VivaApiException> { api.publishTopic("t1") }
        assertEquals("secret", requests.single().headers[ApiPaths.TEACHER_TOKEN_HEADER])
        assertEquals("http://server:8080/api/v1/topics/t1/publish", requests.single().url.toString())
    }

    @Test
    fun overrideIsAPatchWithTheVerdict() = runTest {
        val attempt = Attempt("a1", "t1", "st1", 30_000, AttemptStatus.DONE, createdAt = 1)
        review { json(attempt) }.overridePoint("a1", "k2", Verdict.COVERED, "ok")
        val request = requests.single()
        assertEquals(HttpMethod.Patch, request.method)
        assertEquals("http://server:8080/api/v1/attempts/a1/points/k2", request.url.toString())
        assertTrue("COVERED" in (request.body as io.ktor.http.content.TextContent).text)
    }

    @Test
    fun studentCallsSendNoToken() = runTest {
        client { json(Student("st1", "c1", "An")) }.joinClass("PHYS26", "An")
        assertEquals(null, requests.single().headers[ApiPaths.TEACHER_TOKEN_HEADER])
    }
}
