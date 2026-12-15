package app.viva.server

import app.viva.model.ApiPaths
import app.viva.model.AskTutorRequest
import app.viva.model.Attempt
import app.viva.model.FeedbackEntry
import app.viva.model.FeedbackRating
import app.viva.model.FeedbackSubject
import app.viva.model.JoinClassRequest
import app.viva.model.SendFeedbackRequest
import app.viva.model.Student
import app.viva.model.StudentFeedback
import app.viva.model.TutorRole
import app.viva.model.VivaJson
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class FeedbackRoutesTest {
    private suspend fun HttpClient.gradedAttempt(): Attempt {
        val student = post("${ApiPaths.PREFIX}/classes/join") {
            contentType(ContentType.Application.Json)
            setBody(JoinClassRequest(DEMO_JOIN_CODE, "Lan"))
        }.body<Student>()
        val id = uploadAttempt(student.id, silentWav(seconds = 25)).body<Attempt>().id
        repeat(200) {
            val attempt = get("${ApiPaths.PREFIX}/attempts/$id").body<Attempt>()
            if (attempt.status.isFinished) return attempt
            delay(20)
        }
        fail("Attempt $id did not finish")
    }

    private suspend fun HttpClient.sendFeedback(
        attemptId: String,
        request: SendFeedbackRequest,
        voice: ByteArray? = null,
    ): HttpResponse = submitFormWithBinaryData(
        url = "${ApiPaths.PREFIX}/attempts/$attemptId/feedback",
        formData = formData {
            append(ApiPaths.PART_FEEDBACK, VivaJson.encodeToString(SendFeedbackRequest.serializer(), request))
            if (voice != null) {
                append(
                    ApiPaths.PART_AUDIO,
                    voice,
                    Headers.build {
                        append(HttpHeaders.ContentType, "audio/wav")
                        append(HttpHeaders.ContentDisposition, "filename=\"feedback.wav\"")
                    },
                )
            }
        },
    )

    private suspend fun HttpClient.topicFeedback(token: String = DEMO_TEACHER_TOKEN): HttpResponse =
        get("${ApiPaths.PREFIX}/topics/$DEMO_TOPIC_ID/feedback") { header(ApiPaths.TEACHER_TOKEN_HEADER, token) }

    @Test
    fun theTeacherReadsTheStudentsFeedback() = vivaTest { client ->
        val attempt = client.gradedAttempt()
        val sent = client.sendFeedback(
            attempt.id,
            SendFeedbackRequest(attempt.studentId, FeedbackSubject.GRADING, FeedbackRating.NO, "  Point 6 is right.  "),
        )
        assertEquals(HttpStatusCode.OK, sent.status)
        assertEquals("Point 6 is right.", sent.body<StudentFeedback>().text)

        val entry = client.topicFeedback().body<List<FeedbackEntry>>().single()
        assertEquals("Lan", entry.displayName)
        assertEquals(FeedbackRating.NO, entry.feedback.rating)
        assertTrue(entry.tutorMessages.isEmpty())
    }

    @Test
    fun tutorFeedbackComesWithTheChatItRates() = vivaTest { client ->
        val attempt = client.gradedAttempt()
        client.post("${ApiPaths.PREFIX}/attempts/${attempt.id}/ask") {
            contentType(ContentType.Application.Json)
            setBody(AskTutorRequest(attempt.studentId, "Why partial?"))
        }
        client.sendFeedback(
            attempt.id,
            SendFeedbackRequest(attempt.studentId, FeedbackSubject.TUTOR, FeedbackRating.YES),
        )

        val messages = client.topicFeedback().body<List<FeedbackEntry>>().single().tutorMessages
        assertEquals(listOf(TutorRole.STUDENT, TutorRole.TUTOR), messages.map { it.role })
        assertEquals("Why partial?", messages.first().text)
    }

    @Test
    fun aVoiceNoteIsKeptWithoutTextInMockMode() = vivaTest { client ->
        val attempt = client.gradedAttempt()
        val feedback = client.sendFeedback(
            attempt.id,
            SendFeedbackRequest(attempt.studentId, FeedbackSubject.GRADING, FeedbackRating.PARTLY),
            voice = silentWav(seconds = 3),
        ).body<StudentFeedback>()

        assertTrue(feedback.hasVoice)
        assertNull(feedback.voiceTranscript)
    }

    @Test
    fun aVoiceNoteOverTheLimitIsRefused() = vivaTest { client ->
        val attempt = client.gradedAttempt()
        val response = client.sendFeedback(
            attempt.id,
            SendFeedbackRequest(attempt.studentId, FeedbackSubject.GRADING, FeedbackRating.PARTLY),
            voice = silentWav(seconds = 70),
        )
        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun onlyTheStudentCanSendAndOnlyTheTeacherCanRead() = vivaTest { client ->
        val attempt = client.gradedAttempt()
        val other = client.sendFeedback(
            attempt.id,
            SendFeedbackRequest("someone-else", FeedbackSubject.GRADING, FeedbackRating.YES),
        )
        assertEquals(HttpStatusCode.NotFound, other.status)
        assertEquals(HttpStatusCode.Forbidden, client.topicFeedback(token = "dgnl-teacher-token").status)
    }
}
