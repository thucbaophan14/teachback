package app.viva.server.ai

import app.viva.model.AnalogyCheck
import app.viva.model.FollowUpVerdict
import app.viva.model.Mapping
import app.viva.model.Review
import app.viva.model.Verdict
import app.viva.model.VivaJson
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Runs [ClaudeGrader] through the real Anthropic SDK against a local stub of `POST /v1/messages`,
 * so request building and response handling are both covered without calling the API.
 */
class ClaudeGraderTest {
    private val requests = mutableListOf<JsonObject>()
    private var reply: () -> Pair<HttpStatusCode, String> = { HttpStatusCode.OK to answer("{}") }

    private val stub: EmbeddedServer<*, *> = embeddedServer(Netty, port = 0) {
        routing {
            post("/v1/messages") {
                requests += VivaJson.parseToJsonElement(call.receiveText()).jsonObject
                val (status, body) = reply()
                call.respondText(body, ContentType.Application.Json, status)
            }
        }
    }.start(wait = false)

    private val grader: ClaudeGrader = runBlocking {
        val port = stub.engine.resolvedConnectors().first().port
        ClaudeGrader(
            ClaudeGrader.createClient(apiKey = "test-key", baseUrl = "http://localhost:$port"),
            model = "claude-test",
        )
    }

    @AfterTest
    fun stop() = stub.stop(0, 0)

    /** A Messages API response whose only content block is [text]. */
    private fun answer(text: String, stopReason: String = "end_turn"): String = buildJsonObject {
        put("id", "msg_test")
        put("type", "message")
        put("role", "assistant")
        put("model", "claude-test")
        putJsonArray("content") {
            addJsonObject {
                put("type", "text")
                put("text", text)
            }
        }
        put("stop_reason", stopReason)
        putJsonObject("usage") {
            put("input_tokens", 10)
            put("output_tokens", 20)
        }
    }.toString()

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
    fun gradeSendsPromptSchemaAndEffort() = runBlocking {
        reply = { HttpStatusCode.OK to answer(reviewJson) }

        val review = grader.grade(topic, transcript)

        val sent = requests.single()
        assertEquals("claude-test", sent["model"]!!.jsonPrimitive.content)
        val prompt = sent["messages"]!!.jsonArray[0].jsonObject["content"].toString()
        assertTrue("[k1] Resistance opposes current. | common mistakes: Resistance uses up current" in prompt)
        assertTrue("[s1 00:04-00:09] um like a dam [low-confidence]" in prompt)
        val outputConfig = sent["output_config"]!!.jsonObject
        assertEquals("high", outputConfig["effort"]!!.jsonPrimitive.content)
        val format = outputConfig["format"]!!.jsonObject
        assertEquals("json_schema", format["type"]!!.jsonPrimitive.content)
        assertEquals("object", format["schema"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertTrue("temperature" !in sent, "Current Claude models reject temperature")

        assertEquals(Verdict.COVERED, review.pointResults.single().verdict)
        assertNull(review.analogies.single().breaksDownAt)
        assertEquals(0, review.scorePercent)
    }

    @Test
    fun followUpUsesMediumEffortAndDropsTargetsThatDoNotExist() = runBlocking {
        val followUpJson = """
            {"question": "What if the wire is twice as long?", "targetKeyPointId": "k9", "targetAnalogyIndex": 3}
        """.trimIndent()
        reply = { HttpStatusCode.OK to answer(followUpJson) }
        val review = Review(
            pointResults = emptyList(),
            analogies = listOf(AnalogyCheck("q", "s1", 0, listOf(Mapping("a", "b", true)), null, false, null)),
            summary = "",
        )

        val followUp = grader.followUpQuestion(topic, review)

        assertEquals("medium", requests.single()["output_config"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertEquals("What if the wire is twice as long?", followUp.question)
        assertNull(followUp.targetKeyPointId)
        assertNull(followUp.targetAnalogyIndex)
    }

    @Test
    fun followUpAnswerIsGradedWithQuestionTargetAndTranscript() = runBlocking {
        reply = { HttpStatusCode.OK to answer("""{"verdict": "PARTLY_RESOLVED", "feedback": "Closer."}""") }

        val grade = grader.gradeFollowUp(topic, "What if the wire is longer?", "Key point [k1]: target", transcript)

        val sent = requests.single()
        val prompt = sent["messages"]!!.jsonArray[0].jsonObject["content"].toString()
        assertTrue("Question: What if the wire is longer?" in prompt)
        assertTrue("Key point [k1]: target" in prompt)
        assertTrue("[s1 00:04-00:09] um like a dam [low-confidence]" in prompt)
        assertEquals("medium", sent["output_config"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertEquals(FollowUpVerdict.PARTLY_RESOLVED, grade.verdict)
        assertEquals("Closer.", grade.feedback)
    }

    @Test
    fun refusalBecomesProviderException() = runBlocking {
        reply = { HttpStatusCode.OK to answer("", stopReason = "refusal") }
        val error = assertFailsWith<AiProviderException> { grader.grade(topic, transcript) }
        assertTrue(error.message.orEmpty().contains("refusal"), error.message)
    }

    @Test
    fun malformedJsonBecomesProviderException() = runBlocking {
        reply = { HttpStatusCode.OK to answer("""{"summary": 1}""") }
        assertFailsWith<AiProviderException> { grader.grade(topic, transcript) }
        Unit
    }

    @Test
    fun httpErrorBecomesProviderException() = runBlocking {
        reply = {
            HttpStatusCode.BadRequest to
                """{"type": "error", "error": {"type": "invalid_request_error", "message": "bad model"}}"""
        }
        assertFailsWith<AiProviderException> { grader.grade(topic, transcript) }
        assertEquals(1, requests.size, "400 is not retried")
    }

    @Test
    fun schemasAreValidJsonSchemaForStructuredOutputs() {
        listOf("grade_explanation", "follow_up_question", "grade_follow_up", "extract_key_points").forEach { name ->
            val text = Prompts.schema(name).toString()
            assertTrue("\"additionalProperties\":false" in text, name)
            assertTrue("nullable" !in text && "OBJECT" !in text, "$name still uses the old schema dialect")
            schema(name)
        }
    }
}
