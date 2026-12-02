package app.viva.server.ai

import app.viva.model.VivaJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Waits before each retry after HTTP 429 (SPEC 3.3). */
val RateLimitBackoff: List<Duration> = listOf(2.seconds, 4.seconds, 8.seconds)

private val RequestTimeout = 2.minutes
private const val MAX_ERROR_BODY_CHARS = 500

/** HTTP client for the AI providers. Transcribing four minutes of audio can take a while. */
fun providerHttpClient(engine: HttpClientEngine = OkHttp.create()): HttpClient = HttpClient(engine) {
    expectSuccess = false
    install(ContentNegotiation) { json(VivaJson) }
    install(HttpTimeout) { requestTimeoutMillis = RequestTimeout.inWholeMilliseconds }
}

/** Sends a request, retrying after HTTP 429 with [backoff]. The last response is returned as it is. */
suspend fun retryOnRateLimit(
    backoff: List<Duration> = RateLimitBackoff,
    send: suspend () -> HttpResponse,
): HttpResponse {
    for (wait in backoff) {
        val response = send()
        if (response.status != HttpStatusCode.TooManyRequests) return response
        delay(wait)
    }
    return send()
}

/** Throws [AiProviderException] with the status and the start of the body when [this] is not a success. */
suspend fun HttpResponse.requireSuccess(provider: String): HttpResponse {
    if (!status.isSuccess()) {
        throw AiProviderException("$provider returned HTTP ${status.value}: ${bodyAsText().take(MAX_ERROR_BODY_CHARS)}")
    }
    return this
}
