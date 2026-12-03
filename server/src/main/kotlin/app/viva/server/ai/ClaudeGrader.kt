package app.viva.server.ai

import app.viva.model.FollowUp
import app.viva.model.FollowUpGrade
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.Review
import app.viva.model.Topic
import app.viva.model.Transcript
import app.viva.model.VivaJson
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicException
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import kotlinx.coroutines.future.await
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Grading, follow-up questions and key-point extraction with Claude, through the Anthropic Java SDK. The answer is
 * constrained by the JSON schemas in `resources/prompts` (structured outputs). The model never
 * computes the score; shared code does (SPEC 5.1).
 */
class ClaudeGrader(private val client: AnthropicClient, private val model: String) : Grader {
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
        // Grading decides the student's score, so it gets more thinking than the follow-up question.
        return ask(prompt, GRADE, OutputConfig.Effort.HIGH, Review.serializer())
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
        val followUp = ask(prompt, FOLLOW_UP, OutputConfig.Effort.MEDIUM, FollowUp.serializer())
        return followUp.copy(
            targetKeyPointId = followUp.targetKeyPointId?.takeIf { id -> topic.keyPoints.any { it.id == id } },
            targetAnalogyIndex = followUp.targetAnalogyIndex?.takeIf { it in review.analogies.indices },
        )
    }

    override suspend fun gradeFollowUp(
        topic: Topic,
        question: String,
        target: String,
        answer: Transcript,
    ): FollowUpGrade {
        val prompt = Prompts.render(
            Prompts.template(GRADE_FOLLOW_UP),
            mapOf(
                "title" to topic.title,
                "language" to topic.language.promptName(),
                "question" to question,
                "targetDescription" to target,
                "segments" to formatSegments(answer),
            ),
        )
        return ask(prompt, GRADE_FOLLOW_UP, OutputConfig.Effort.MEDIUM, FollowUpGrade.serializer())
    }

    override suspend fun extractKeyPoints(sourceText: String, language: Language): List<KeyPoint> {
        val prompt = Prompts.render(
            Prompts.template(EXTRACT),
            mapOf("language" to language.promptName(), "sourceText" to sourceText),
        )
        return ask(prompt, EXTRACT, OutputConfig.Effort.MEDIUM, ExtractedKeyPoints.serializer()).asKeyPoints
    }

    private suspend fun <T> ask(
        prompt: String,
        name: String,
        effort: OutputConfig.Effort,
        serializer: KSerializer<T>,
    ): T {
        val params = MessageCreateParams.builder()
            .model(model)
            .maxTokens(MAX_TOKENS)
            .outputConfig(
                OutputConfig.builder()
                    .effort(effort)
                    .format(JsonOutputFormat.builder().schema(schema(name)).build())
                    .build(),
            )
            .addUserMessage(prompt)
            .build()
        val message = try {
            client.async().messages().create(params).await()
        } catch (e: AnthropicException) {
            throw AiProviderException("$PROVIDER request for $name failed: ${e.message}", e)
        }
        return decode(answerText(message, name), name, serializer)
    }

    companion object {
        private const val PROVIDER = "Claude"
        private const val GRADE = "grade_explanation"
        private const val FOLLOW_UP = "follow_up_question"
        private const val GRADE_FOLLOW_UP = "grade_follow_up"
        private const val EXTRACT = "extract_key_points"
        private const val MAX_TOKENS = 16_000L

        /** The SDK retries 429, 5xx and connection errors with backoff; one more try than its default. */
        private const val MAX_RETRIES = 3

        fun createClient(apiKey: String, baseUrl: String? = null): AnthropicClient = AnthropicOkHttpClient.builder()
            .apiKey(apiKey)
            .maxRetries(MAX_RETRIES)
            .apply { if (baseUrl != null) baseUrl(baseUrl) }
            .build()
    }
}

/** The JSON text of a finished answer. Refusals and cut-off answers become [AiProviderException]. */
internal fun answerText(message: Message, name: String): String {
    val stopReason = message.stopReason().orElse(null)
    if (stopReason != StopReason.END_TURN) {
        val details = message.stopDetails().map { " (${it.category()})" }.orElse("")
        throw AiProviderException("Claude stopped with $stopReason$details for $name")
    }
    return message.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
        .ifBlank { throw AiProviderException("Claude returned no text for $name") }
}

internal fun <T> decode(text: String, name: String, serializer: KSerializer<T>): T = try {
    VivaJson.decodeFromString(serializer, text)
} catch (e: IllegalArgumentException) {
    // SerializationException is an IllegalArgumentException, so this covers bad JSON and wrong shapes.
    throw AiProviderException("Claude returned JSON that does not match $name", e)
}

/** The response schema for [name], as the SDK's schema type. */
internal fun schema(name: String): JsonOutputFormat.Schema {
    val properties = (Prompts.schema(name) as JsonObject).mapValues { (_, value) -> JsonValue.from(plain(value)) }
    return JsonOutputFormat.Schema.builder().putAllAdditionalProperties(properties).build()
}

/** kotlinx JSON to the plain maps, lists and values that [JsonValue.from] accepts. */
private fun plain(element: JsonElement): Any? = when (element) {
    is JsonNull -> null

    is JsonObject -> element.mapValues { plain(it.value) }

    is JsonArray -> element.map(::plain)

    is JsonPrimitive -> when {
        element.isString -> element.content
        element.booleanOrNull != null -> element.booleanOrNull
        element.longOrNull != null -> element.longOrNull
        else -> element.content.toDouble()
    }
}
