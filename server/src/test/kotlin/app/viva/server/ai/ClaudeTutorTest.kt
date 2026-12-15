package app.viva.server.ai

import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.TutorMessage
import app.viva.model.TutorRole
import app.viva.model.Verdict
import app.viva.model.VivaJson
import io.ktor.http.ContentType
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
import kotlin.test.assertTrue

/** Runs [ClaudeTutor] through the real Anthropic SDK against a local stub of `POST /v1/messages`. */
class ClaudeTutorTest {
    private val requests = mutableListOf<JsonObject>()
    private var reply: String = answer("Because the wire resists the flow.")

    private val stub: EmbeddedServer<*, *> = embeddedServer(Netty, port = 0) {
        routing {
            post("/v1/messages") {
                requests += VivaJson.parseToJsonElement(call.receiveText()).jsonObject
                call.respondText(reply, ContentType.Application.Json)
            }
        }
    }.start(wait = false)

    private val tutor: ClaudeTutor = runBlocking {
        val port = stub.engine.resolvedConnectors().first().port
        ClaudeTutor(ClaudeGrader.createClient(apiKey = "test-key", baseUrl = "http://localhost:$port"), "claude-test")
    }

    private val attempt = Attempt(
        id = "a1",
        topicId = "t1",
        studentId = "st1",
        durationMs = 30_000,
        status = AttemptStatus.DONE,
        transcript = transcript,
        review = Review(
            pointResults = listOf(PointResult("k1", Verdict.PARTIAL, emptyList(), "Say what it opposes.")),
            analogies = emptyList(),
            summary = "Close.",
        ),
        createdAt = 0,
    )

    @AfterTest
    fun stop() = stub.stop(0, 0)

    private fun answer(text: String, stopReason: String = "end_turn"): String = buildJsonObject {
        put("id", "msg_test")
        put("type", "message")
        put("role", "assistant")
        put("model", "claude-test")
        putJsonArray("content") {
            if (text.isNotEmpty()) {
                addJsonObject {
                    put("type", "text")
                    put("text", text)
                }
            }
        }
        put("stop_reason", stopReason)
        putJsonObject("usage") {
            put("input_tokens", 1_200)
            put("output_tokens", 300)
        }
    }.toString()

    @Test
    fun sendsTheAttemptAsSystemPromptAndTheChatAsMessages() = runBlocking {
        val history =
            listOf(TutorMessage(TutorRole.STUDENT, "What is resistance?"), TutorMessage(TutorRole.TUTOR, "It…"))
        val prompt = tutorPrompt(topic, attempt, focusKeyPointId = "k1", history = history, question = "Why partial?")

        val result = tutor.answer(prompt)

        assertEquals("Because the wire resists the flow.", result.text)
        assertEquals(1_200, result.inputTokens)
        assertEquals(300, result.outputTokens)
        val sent = requests.single()
        assertEquals(TUTOR_MAX_OUTPUT_TOKENS, sent["max_tokens"]!!.jsonPrimitive.content.toLong())
        assertEquals("low", sent["output_config"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        val system = sent["system"].toString()
        assertTrue("Point 1 [k1] Resistance opposes current." in system, system)
        assertTrue("[s1 00:04-00:09] um like a dam [low-confidence]" in system)
        assertTrue("The student is asking about point 1." in system)
        val roles = sent["messages"]!!.jsonArray.map { it.jsonObject["role"]!!.jsonPrimitive.content }
        assertEquals(listOf("user", "assistant", "user"), roles)
        assertTrue("Why partial?" in sent["messages"]!!.jsonArray.last().toString())
    }

    @Test
    fun aRefusalComesBackBlankWithItsTokens() = runBlocking {
        reply = answer("", stopReason = "refusal")
        val result = tutor.answer(tutorPrompt(topic, attempt, null, emptyList(), "Why?"))
        assertEquals("", result.text)
        assertEquals(300, result.outputTokens)
    }
}
