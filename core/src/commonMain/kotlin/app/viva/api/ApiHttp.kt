package app.viva.api

import app.viva.model.ApiPaths
import app.viva.model.ErrorResponse
import app.viva.model.VivaJson
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.io.IOException

/** Creates the Ktor engine of the current platform: Darwin on iOS, OkHttp on the JVM (SPEC 3.1). */
expect fun createHttpClientEngine(): HttpClientEngine

/**
 * The HTTP layer shared by the student and teacher clients. [serverUrl] and [teacherToken] are
 * read on every request, so a changed server address or class applies at once. The token header
 * is sent only when a teacher class is open (SPEC 9).
 */
class ApiHttp(engine: HttpClientEngine, val serverUrl: () -> String, teacherToken: () -> String?) {
    val client = HttpClient(engine) {
        expectSuccess = false
        install(ContentNegotiation) { json(VivaJson) }
        defaultRequest { teacherToken()?.let { header(ApiPaths.TEACHER_TOKEN_HEADER, it) } }
    }

    fun url(path: String): String = serverUrl().trimEnd('/') + ApiPaths.PREFIX + path

    /** Sends a request and decodes the body. Network and HTTP errors become [VivaApiException]. */
    suspend inline fun <reified T> request(send: HttpClient.() -> HttpResponse): T {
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
}

/** Sets a JSON request body. */
inline fun <reified T> HttpRequestBuilder.jsonBody(body: T) {
    contentType(ContentType.Application.Json)
    setBody(body)
}
