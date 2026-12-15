package app.viva.server.ai

import app.viva.model.TutorRole
import com.anthropic.client.AnthropicClient
import com.anthropic.errors.AnthropicException
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import kotlinx.coroutines.future.await

/**
 * The tutor with Claude: plain text answers, low effort because these are short chat replies.
 * The model never changes a score; it only explains.
 */
class ClaudeTutor(private val client: AnthropicClient, private val model: String) : Tutor {
    override suspend fun answer(prompt: TutorPrompt): TutorAnswer {
        val params = MessageCreateParams.builder()
            .model(model)
            .maxTokens(TUTOR_MAX_OUTPUT_TOKENS)
            .system(prompt.system)
            .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
            .apply {
                prompt.history.forEach { message ->
                    when (message.role) {
                        TutorRole.STUDENT -> addUserMessage(message.text)
                        TutorRole.TUTOR -> addAssistantMessage(message.text)
                    }
                }
            }
            .addUserMessage(prompt.question)
            .build()
        val message = try {
            client.async().messages().create(params).await()
        } catch (e: AnthropicException) {
            throw AiProviderException("Claude request for the tutor failed: ${e.message}", e)
        }
        // A refusal or an empty answer still used tokens, so it comes back with a blank text instead of an error.
        val text = message.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("").trim()
        val usage = message.usage()
        return TutorAnswer(text, inputTokens = usage.inputTokens(), outputTokens = usage.outputTokens())
    }
}
