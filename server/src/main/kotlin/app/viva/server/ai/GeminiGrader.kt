package app.viva.server.ai

import app.viva.model.FollowUp
import app.viva.model.Review
import app.viva.model.Topic
import app.viva.model.Transcript
import app.viva.model.VivaJson
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Grading and follow-up questions with Gemini `generateContent`, JSON output constrained by a
 * response schema (SPEC 3.4, 8.2, 8.3). The model never computes the score.
 */
class GeminiGrader(
    private val client: HttpClient,
    private val apiKey: String,
    private val model: String,
    private val baseUrl: String = DEFAULT_BASE_URL,
) : Grader {
    override suspend fun grade(topic: Topic, transcript: Transcript): Review {
        val prompt = Prompts.render(
            Prompts.template(GRADE),
            mapOf(
                "title" to topic.title,
                "language" to topic.language.promptName(),
                "keyPoints" to formatKeyPoints(topic.keyPoints),
                "segments" to formatSegments(transcript),
            ),
        )
        return generate(prompt, GRADE, GRADING_TEMPERATURE, Review.serializer())
    }

    override suspend fun followUpQuestion(topic: Topic, review: Review): FollowUp {
        val prompt = Prompts.render(
            Prompts.template(FOLLOW_UP),
            mapOf(
                "title" to topic.title,
                "language" to topic.language.promptName(),
                "reviewJson" to VivaJson.encodeToString(Review.serializer(), review),
            ),
        )
        val followUp = generate(prompt, FOLLOW_UP, FOLLOW_UP_TEMPERATURE, FollowUp.serializer())
        return followUp.copy(
            targetKeyPointId = followUp.targetKeyPointId?.takeIf { id -> topic.keyPoints.any { it.id == id } },
            targetAnalogyIndex = followUp.targetAnalogyIndex?.takeIf { it in review.analogies.indices },
        )
    }

    private suspend fun <T> generate(prompt: String, name: String, temperature: Double, serializer: KSerializer<T>): T {
        val response = retryOnRateLimit {
            client.post("$baseUrl/models/$model:generateContent") {
                header(API_KEY_HEADER, apiKey)
                contentType(ContentType.Application.Json)
                setBody(requestBody(prompt, Prompts.schema(name), temperature))
            }
        }.requireSuccess(PROVIDER)
        val text = response.body<GenerateContentResponse>().firstText()
            ?: throw AiProviderException("$PROVIDER returned no text for $name")
        return try {
            VivaJson.decodeFromString(serializer, text)
        } catch (e: IllegalArgumentException) {
            // SerializationException is an IllegalArgumentException, so this covers bad JSON and wrong shapes.
            throw AiProviderException("$PROVIDER returned JSON that does not match $name", e)
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        private const val PROVIDER = "Gemini"
        private const val API_KEY_HEADER = "x-goog-api-key"
        private const val GRADE = "grade_explanation"
        private const val FOLLOW_UP = "follow_up_question"
        private const val GRADING_TEMPERATURE = 0.0

        /** A little variety, so a student who retries does not get the same question every time. */
        private const val FOLLOW_UP_TEMPERATURE = 0.4
    }
}

/** Body of a `generateContent` request with JSON output. */
fun requestBody(prompt: String, schema: JsonElement, temperature: Double): JsonObject = buildJsonObject {
    putJsonArray("contents") {
        addJsonObject {
            put("role", "user")
            putJsonArray("parts") { addJsonObject { put("text", prompt) } }
        }
    }
    putJsonObject("generationConfig") {
        put("responseMimeType", "application/json")
        put("responseSchema", schema)
        put("temperature", temperature)
    }
}

@Serializable
data class GenerateContentResponse(val candidates: List<Candidate> = emptyList()) {
    /** The text of the first candidate, or `null` when the answer was blocked or empty. */
    fun firstText(): String? = candidates.firstOrNull()?.content?.parts?.mapNotNull { it.text }?.joinToString("")
        ?.takeIf { it.isNotBlank() }
}

@Serializable
data class Candidate(val content: CandidateContent? = null, val finishReason: String? = null)

@Serializable
data class CandidateContent(val parts: List<CandidatePart> = emptyList())

@Serializable
data class CandidatePart(val text: String? = null)
