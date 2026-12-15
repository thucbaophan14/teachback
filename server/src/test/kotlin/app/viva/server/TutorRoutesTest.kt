package app.viva.server

import app.viva.model.ApiPaths
import app.viva.model.AskTutorRequest
import app.viva.model.Attempt
import app.viva.model.ErrorResponse
import app.viva.model.JoinClassRequest
import app.viva.model.Student
import app.viva.model.TutorReply
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.delay
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration

class TutorRoutesTest {
    private fun tutorTest(config: (java.io.File) -> ServerConfig, block: suspend (HttpClient) -> Unit) =
        testApplication {
            val dataDir = Files.createTempDirectory("viva-tutor-test").toFile()
            application { module(config(dataDir)) }
            val client = createClient { install(ContentNegotiation) { json(app.viva.model.VivaJson) } }
            try {
                block(client)
            } finally {
                dataDir.deleteRecursively()
            }
        }

    private fun mockConfig(dataDir: java.io.File, dailyUsd: Double = 1.0) = ServerConfig(
        dataDir = dataDir,
        mockStepDelay = Duration.ZERO,
        claudeInputUsdPerMillion = 4.0,
        claudeOutputUsdPerMillion = 20.0,
        tutorDailyUsd = dailyUsd,
    )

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

    private suspend fun HttpClient.ask(attemptId: String, request: AskTutorRequest): HttpResponse =
        post("${ApiPaths.PREFIX}/attempts/$attemptId/ask") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }

    @Test
    fun theStudentGetsAnAnswer() = tutorTest({ mockConfig(it) }) { client ->
        val attempt = client.gradedAttempt()
        val response = client.ask(
            attempt.id,
            AskTutorRequest(attempt.studentId, "Why is point 4 partial?", keyPointId = "k4"),
        )

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue("Electric resistance" in response.body<TutorReply>().answer)
    }

    @Test
    fun anotherStudentCannotAskAboutTheAttempt() = tutorTest({ mockConfig(it) }) { client ->
        val attempt = client.gradedAttempt()
        assertEquals(HttpStatusCode.NotFound, client.ask(attempt.id, AskTutorRequest("someone-else", "Why?")).status)
    }

    @Test
    fun aBlankQuestionIsRefused() = tutorTest({ mockConfig(it) }) { client ->
        val attempt = client.gradedAttempt()
        assertEquals(HttpStatusCode.BadRequest, client.ask(attempt.id, AskTutorRequest(attempt.studentId, " ")).status)
    }

    @Test
    fun aQuestionThatCouldPassTheDailyLimitIsRefused() = tutorTest({ mockConfig(it, dailyUsd = 0.05) }) { client ->
        // The worst case alone, 4 000 output tokens at $20 per million, is $0.08.
        val attempt = client.gradedAttempt()
        val response = client.ask(attempt.id, AskTutorRequest(attempt.studentId, "Why?"))

        assertEquals(HttpStatusCode.TooManyRequests, response.status)
        assertTrue("tomorrow" in response.body<ErrorResponse>().message)
    }
}
