package app.viva.api

import app.viva.model.ApiPaths
import app.viva.model.Attempt
import app.viva.model.ErrorResponse
import app.viva.model.HealthResponse
import app.viva.model.JoinClassRequest
import app.viva.model.Student
import app.viva.model.TopicForStudent
import app.viva.model.VivaJson
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.io.IOException

/** Creates the Ktor engine of the current platform: Darwin on iOS, OkHttp on the JVM (SPEC 3.1). */
expect fun createHttpClientEngine(): HttpClientEngine

/**
 * [VivaRepository] backed by the REST API (SPEC 7).
 * [serverUrl] is read on every request, so a changed server address applies at once.
 */
class VivaApiClient(engine: HttpClientEngine, private val serverUrl: () -> String) : VivaRepository {
    private val client = HttpClient(engine) {
        expectSuccess = false
        install(ContentNegotiation) { json(VivaJson) }
    }

    override suspend fun health(): HealthResponse = request { get(url("/health")) }

    override suspend fun joinClass(joinCode: String, displayName: String): Student = request {
        post(url("/classes/join")) {
            contentType(ContentType.Application.Json)
            setBody(JoinClassRequest(joinCode = joinCode, displayName = displayName))
        }
    }

    override suspend fun studentTopics(classId: String): List<TopicForStudent> =
        request { get(url("/classes/$classId/topics")) }

    override suspend fun uploadAttempt(topicId: String, studentId: String, wav: ByteArray): Attempt = request {
        submitFormWithBinaryData(
            url = url("/attempts"),
            formData = formData {
                append(ApiPaths.PART_TOPIC_ID, topicId)
                append(ApiPaths.PART_STUDENT_ID, studentId)
                append(
                    ApiPaths.PART_AUDIO,
                    wav,
                    Headers.build {
                        append(HttpHeaders.ContentType, WAV_CONTENT_TYPE)
                        append(HttpHeaders.ContentDisposition, "filename=\"recording.wav\"")
                    },
                )
            },
        )
    }

    override suspend fun attempt(attemptId: String): Attempt = request { get(url("/attempts/$attemptId")) }

    override suspend fun attemptAudio(attemptId: String): ByteArray = request { get(url("/attempts/$attemptId/audio")) }

    override suspend fun studentAttempts(studentId: String): List<Attempt> =
        request { get(url("/students/$studentId/attempts")) }

    private fun url(path: String): String = serverUrl().trimEnd('/') + ApiPaths.PREFIX + path

    /** Sends a request and decodes the body. Network and HTTP errors become [VivaApiException]. */
    private suspend inline fun <reified T> request(send: HttpClient.() -> HttpResponse): T {
        val response = try {
            client.send()
        } catch (e: IOException) {
            throw VivaApiException(
                "Cannot reach the server at ${serverUrl()}. Check the server address and your connection.",
                cause = e,
            )
        }
        if (!response.status.isSuccess()) {
            val message = runCatching { response.body<ErrorResponse>().message }
                .getOrElse { "The server answered with an error (${response.status.value})." }
            throw VivaApiException(message, statusCode = response.status.value)
        }
        return response.body()
    }

    private companion object {
        const val WAV_CONTENT_TYPE = "audio/wav"
    }
}
