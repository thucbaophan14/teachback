package app.viva.server

import app.viva.model.ApiPaths
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.ErrorResponse
import app.viva.model.FollowUpVerdict
import app.viva.model.JoinClassRequest
import app.viva.model.Student
import app.viva.model.Verdict
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

class AttemptRoutesTest {
    private suspend fun HttpClient.join(): Student = post("${ApiPaths.PREFIX}/classes/join") {
        contentType(ContentType.Application.Json)
        setBody(JoinClassRequest(DEMO_JOIN_CODE, "Lan"))
    }.body()

    private suspend fun HttpClient.awaitFinished(attemptId: String): Attempt {
        repeat(200) {
            val attempt = get("${ApiPaths.PREFIX}/attempts/$attemptId").body<Attempt>()
            if (attempt.status.isFinished) return attempt
            delay(20)
        }
        fail("Attempt $attemptId did not finish")
    }

    @Test
    fun fullMockPipeline() = vivaTest { client ->
        val student = client.join()
        val audio = silentWav(seconds = 25)

        val uploaded = client.uploadAttempt(student.id, audio).body<Attempt>()
        assertEquals(AttemptStatus.UPLOADED, uploaded.status)
        assertEquals(25_000, uploaded.durationMs)

        val done = client.awaitFinished(uploaded.id)
        assertEquals(AttemptStatus.DONE, done.status)
        val review = assertNotNull(done.review)
        // k1-k3 covered, k4 partial, k5 missing, k6 incorrect: 3.5 / 6.
        assertEquals(58, review.scorePercent)
        assertEquals(Verdict.INCORRECT, review.pointResults.single { it.keyPointId == "k6" }.verdict)
        assertEquals(Verdict.PARTIAL, review.pointResults.single { it.keyPointId == "k4" }.verdict)
        assertTrue(review.pointResults.none { it.evidenceRejected }, "Fixture quotes must match the transcript")
        assertEquals(21_000, review.pointResults.single { it.keyPointId == "k6" }.evidence.single().startMs)
        assertTrue(review.analogies.single().mappings.any { !it.correct })
        assertEquals(13_000, review.analogies.single().startMs)
        assertEquals("k6", done.followUp?.targetKeyPointId)
        assertEquals(7, done.transcript?.segments?.size)

        val downloaded = client.get("${ApiPaths.PREFIX}/attempts/${done.id}/audio")
        assertEquals("audio/wav", downloaded.headers["Content-Type"])
        assertContentEquals(audio, downloaded.readRawBytes())

        val history = client.get("${ApiPaths.PREFIX}/students/${student.id}/attempts").body<List<Attempt>>()
        assertEquals(listOf(done.id), history.map { it.id })
    }

    @Test
    fun followUpAnswerIsGradedSynchronously() = vivaTest { client ->
        val done = client.awaitFinished(
            client.uploadAttempt(client.join().id, silentWav(seconds = 25)).body<Attempt>().id,
        )

        val response = client.answerFollowUp(done.id, silentWav(seconds = 30))

        assertEquals(HttpStatusCode.OK, response.status)
        val followUp = assertNotNull(response.body<Attempt>().followUp)
        assertEquals(FollowUpVerdict.PARTLY_RESOLVED, followUp.answerVerdict)
        assertTrue(followUp.answerFeedback.orEmpty().isNotBlank())
        assertEquals(7, followUp.answerTranscript?.segments?.size)
        assertEquals(followUp, client.get("${ApiPaths.PREFIX}/attempts/${done.id}").body<Attempt>().followUp)
    }

    @Test
    fun followUpAnswerOver65SecondsIsRejected() = vivaTest { client ->
        val done = client.awaitFinished(
            client.uploadAttempt(client.join().id, silentWav(seconds = 25)).body<Attempt>().id,
        )
        assertEquals(HttpStatusCode.BadRequest, client.answerFollowUp(done.id, silentWav(seconds = 66)).status)
    }

    @Test
    fun followUpForUnknownAttemptIsNotFound() = vivaTest { client ->
        assertEquals(HttpStatusCode.NotFound, client.answerFollowUp("nope", silentWav(seconds = 30)).status)
    }

    @Test
    fun recordingUnder20SecondsIsRejected() = vivaTest { client ->
        val response = client.uploadAttempt(client.join().id, silentWav(seconds = 5))
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertTrue("too short" in response.body<ErrorResponse>().message)
    }

    @Test
    fun recordingOverTheTimeLimitIsRejected() = vivaTest { client ->
        val response = client.uploadAttempt(client.join().id, silentWav(seconds = 246))
        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun nonWavUploadIsRejected() = vivaTest { client ->
        val response = client.uploadAttempt(client.join().id, "hello".encodeToByteArray())
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals("The recording is not a WAV file.", response.body<ErrorResponse>().message)
    }

    @Test
    fun unknownStudentOrTopicIsNotFound() = vivaTest { client ->
        assertEquals(HttpStatusCode.NotFound, client.uploadAttempt("nobody", silentWav(seconds = 25)).status)
        val student = client.join()
        assertEquals(
            HttpStatusCode.NotFound,
            client.uploadAttempt(student.id, silentWav(seconds = 25), topicId = "nope").status,
        )
    }

    @Test
    fun unknownAttemptIsNotFound() = vivaTest { client ->
        assertEquals(HttpStatusCode.NotFound, client.get("${ApiPaths.PREFIX}/attempts/nope").status)
        assertEquals(HttpStatusCode.NotFound, client.get("${ApiPaths.PREFIX}/attempts/nope/audio").status)
    }
}
