package app.viva.server.ai

import app.viva.model.AnalogyCheck
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.Mapping
import app.viva.model.Review
import app.viva.model.Segment
import app.viva.model.Topic
import app.viva.model.Transcript
import app.viva.model.Verdict
import app.viva.model.VivaJson
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.post
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration

private val JsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

private class Recorder {
    val requests = mutableListOf<HttpRequestData>()

    fun client(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) = providerHttpClient(
        MockEngine { request ->
            requests += request
            handler(request)
        },
    )
}

internal val topic = Topic(
    id = "t1",
    classId = "c1",
    title = "Electric resistance",
    language = Language.EN,
    sourceText = "",
    keyPoints = listOf(KeyPoint("k1", "Resistance opposes current.", listOf("Resistance uses up current"))),
)

internal val transcript = Transcript(
    listOf(
        Segment("s0", 0, 4_000, "Resistance opposes the current.", lowConfidence = false),
        Segment("s1", 4_000, 9_500, "um like a dam", lowConfidence = true),
    ),
)

class PromptsTest {
    @Test
    fun renderReplacesKnownPlaceholdersOnly() {
        val text = Prompts.render("Hi {name}, keep {other} and {\"json\": 1}", mapOf("name" to "{title}"))
        assertEquals("Hi {title}, keep {other} and {\"json\": 1}", text)
    }

    @Test
    fun keyPointLinesFollowTheSpec() {
        val points = listOf(KeyPoint("k1", "A", listOf("x", "y")), KeyPoint("k2", "B"))
        assertEquals("[k1] A | common mistakes: x; y\n[k2] B", formatKeyPoints(points))
    }

    @Test
    fun segmentLinesShowTimesAndLowConfidence() {
        assertEquals(
            "[s0 00:00-00:04] Resistance opposes the current.\n[s1 00:04-00:09] um like a dam [low-confidence]",
            formatSegments(transcript),
        )
    }

    @Test
    fun everyPromptHasItsSchemaAndNoLeftoverPlaceholders() {
        listOf("grade_explanation", "follow_up_question").forEach { name ->
            assertEquals("object", Prompts.schema(name).jsonObject["type"]?.jsonPrimitive?.content)
            val rendered = Prompts.render(
                Prompts.template(name),
                mapOf("title" to "", "language" to "", "keyPoints" to "", "segments" to "", "reviewJson" to ""),
            )
            assertTrue(Regex("""\{[a-zA-Z]+}""").find(rendered) == null, "Placeholder left in $name")
        }
    }
}

class RetryTest {
    @Test
    fun retriesAfterRateLimitThenSucceeds() = runTest {
        val recorder = Recorder()
        var calls = 0
        val client = recorder.client {
            calls++
            if (calls < 3) respond("", HttpStatusCode.TooManyRequests) else respond("ok")
        }
        val response = retryOnRateLimit(List(3) { Duration.ZERO }) { client.post("http://x") }
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(3, calls)
    }

    @Test
    fun givesUpAfterTheBackoffList() = runTest {
        val recorder = Recorder()
        val client = recorder.client { respond("slow down", HttpStatusCode.TooManyRequests) }
        val error = assertFailsWith<AiProviderException> {
            retryOnRateLimit(List(3) { Duration.ZERO }) { client.post("http://x") }.requireSuccess("Test")
        }
        assertEquals(4, recorder.requests.size)
        assertTrue(error.message.orEmpty().contains("429"))
    }

    @Test
    fun backoffMatchesTheSpec() = assertEquals(listOf(2, 4, 8), RateLimitBackoff.map { it.inWholeSeconds.toInt() })
}

class GroqTranscriberTest {
    @Test
    fun sendsMultipartAndMapsSegments() = runTest {
        val recorder = Recorder()
        val body = """
            {"text": "...", "segments": [
              {"id": 0, "start": 0.0, "end": 3.52, "text": " Resistance opposes current.", "avg_logprob": -0.2, "no_speech_prob": 0.01},
              {"id": 1, "start": 3.52, "end": 4.0, "text": "  ", "avg_logprob": -0.2, "no_speech_prob": 0.01},
              {"id": 2, "start": 4.0, "end": 6.25, "text": "mumble", "avg_logprob": -1.4, "no_speech_prob": 0.1}
            ]}
        """.trimIndent()
        val client = recorder.client { respond(body, HttpStatusCode.OK, JsonHeaders) }
        val audio = File.createTempFile("viva", ".wav").apply { writeBytes(byteArrayOf(1, 2)) }

        val result = GroqTranscriber(client, apiKey = "key", model = "whisper-x", baseUrl = "http://groq")
            .transcribe(audio, Language.VI)

        val request = recorder.requests.single()
        assertEquals("http://groq/audio/transcriptions", request.url.toString())
        assertEquals("Bearer key", request.headers[HttpHeaders.Authorization])
        assertTrue(request.body.contentType.toString().startsWith("multipart/form-data"))
        assertEquals(listOf("s0", "s1"), result.segments.map { it.id })
        assertEquals("Resistance opposes current.", result.segments[0].text)
        assertEquals(3_520, result.segments[0].endMs)
        assertEquals(listOf(false, true), result.segments.map { it.lowConfidence })
    }

    @Test
    fun liveTranscriberWithoutBackoffDoesNotRetryRateLimits() = runTest {
        val recorder = Recorder()
        val client = recorder.client { respond("slow down", HttpStatusCode.TooManyRequests) }
        val audio = File.createTempFile("viva", ".wav")
        assertFailsWith<AiProviderException> {
            GroqTranscriber(client, "key", "m", "http://groq", rateLimitBackoff = emptyList())
                .transcribe(audio, Language.EN)
        }
        assertEquals(1, recorder.requests.size)
    }

    @Test
    fun httpErrorBecomesProviderException() = runTest {
        val client = Recorder().client { respond("""{"error": "bad key"}""", HttpStatusCode.Unauthorized) }
        val audio = File.createTempFile("viva", ".wav")
        val error = assertFailsWith<AiProviderException> {
            GroqTranscriber(client, "key", "m", "http://groq").transcribe(audio, Language.EN)
        }
        assertTrue(error.message.orEmpty().contains("401"))
    }
}
