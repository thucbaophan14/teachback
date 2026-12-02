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
import io.ktor.http.content.OutgoingContent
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

private val topic = Topic(
    id = "t1",
    classId = "c1",
    title = "Electric resistance",
    language = Language.EN,
    sourceText = "",
    keyPoints = listOf(KeyPoint("k1", "Resistance opposes current.", listOf("Resistance uses up current"))),
)

private val transcript = Transcript(
    listOf(
        Segment("s0", 0, 4_000, "Resistance opposes the current.", lowConfidence = false),
        Segment("s1", 4_000, 9_500, "um like a dam", lowConfidence = true),
    ),
)

/** A Gemini answer whose only part is [json]. */
private fun geminiAnswer(json: String): String = buildJsonObject {
    putJsonArray("candidates") {
        addJsonObject {
            putJsonObject("content") { putJsonArray("parts") { addJsonObject { put("text", json) } } }
            put("finishReason", "STOP")
        }
    }
}.toString()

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
            assertEquals("OBJECT", Prompts.schema(name).jsonObject["type"]?.jsonPrimitive?.content)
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
        assertTrue((request.body as OutgoingContent).contentType.toString().startsWith("multipart/form-data"))
        assertEquals(listOf("s0", "s1"), result.segments.map { it.id })
        assertEquals("Resistance opposes current.", result.segments[0].text)
        assertEquals(3_520, result.segments[0].endMs)
        assertEquals(listOf(false, true), result.segments.map { it.lowConfidence })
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

class GeminiGraderTest {
    private val reviewJson = """
        {"pointResults": [{"keyPointId": "k1", "verdict": "COVERED",
          "evidence": [{"segmentId": "s0", "quote": "Resistance opposes the current"}],
          "feedback": "You said it."}],
         "analogies": [{"quote": "like a dam", "segmentId": "s1",
          "mappings": [{"analogyElement": "dam", "conceptElement": "resistor", "correct": true}],
          "breakMatters": false}],
         "summary": "Good start."}
    """.trimIndent()

    @Test
    fun gradeSendsPromptSchemaAndZeroTemperature() = runTest {
        val recorder = Recorder()
        val client = recorder.client { respond(geminiAnswer(reviewJson), HttpStatusCode.OK, JsonHeaders) }

        val review = GeminiGrader(
            client,
            apiKey = "key",
            model = "flash-x",
            baseUrl = "http://gemini",
        ).grade(topic, transcript)

        val request = recorder.requests.single()
        assertEquals("http://gemini/models/flash-x:generateContent", request.url.toString())
        assertEquals("key", request.headers["x-goog-api-key"])
        val sent = VivaJson.parseToJsonElement(
            (request.body as TextContent).text,
        ).jsonObject
        val prompt = sent["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!
            .jsonPrimitive.content
        assertTrue("[k1] Resistance opposes current. | common mistakes: Resistance uses up current" in prompt)
        assertTrue("[s1 00:04-00:09] um like a dam [low-confidence]" in prompt)
        val config = sent["generationConfig"] as JsonObject
        assertEquals("0.0", config["temperature"]!!.jsonPrimitive.content)
        assertEquals("application/json", config["responseMimeType"]!!.jsonPrimitive.content)

        assertEquals(Verdict.COVERED, review.pointResults.single().verdict)
        assertNull(review.analogies.single().breaksDownAt)
        assertEquals(0, review.scorePercent)
    }

    @Test
    fun followUpDropsTargetsThatDoNotExist() = runTest {
        val answer = """
            {"question": "What if the wire is twice as long?", "targetKeyPointId": "k9", "targetAnalogyIndex": 3}
        """.trimIndent()
        val client = Recorder().client { respond(geminiAnswer(answer), HttpStatusCode.OK, JsonHeaders) }
        val review = Review(
            pointResults = emptyList(),
            analogies = listOf(AnalogyCheck("q", "s1", 0, listOf(Mapping("a", "b", true)), null, false, null)),
            summary = "",
        )

        val followUp = GeminiGrader(client, "key", "m", "http://gemini").followUpQuestion(topic, review)

        assertEquals("What if the wire is twice as long?", followUp.question)
        assertNull(followUp.targetKeyPointId)
        assertNull(followUp.targetAnalogyIndex)
    }

    @Test
    fun blockedAnswerBecomesProviderException() = runTest {
        val client = Recorder().client {
            respond("""{"candidates": [{"finishReason": "SAFETY"}]}""", HttpStatusCode.OK, JsonHeaders)
        }
        assertFailsWith<AiProviderException> {
            GeminiGrader(client, "key", "m", "http://gemini").grade(topic, transcript)
        }
    }

    @Test
    fun malformedJsonBecomesProviderException() = runTest {
        val client = Recorder().client { respond(geminiAnswer("""{"summary": 1}"""), HttpStatusCode.OK, JsonHeaders) }
        assertFailsWith<AiProviderException> {
            GeminiGrader(client, "key", "m", "http://gemini").grade(topic, transcript)
        }
    }
}
