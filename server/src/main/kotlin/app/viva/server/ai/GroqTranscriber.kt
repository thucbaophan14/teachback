package app.viva.server.ai

import app.viva.grading.LowConfidence
import app.viva.model.Language
import app.viva.model.Segment
import app.viva.model.Transcript
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File
import kotlin.math.roundToLong
import kotlin.time.Duration

/**
 * Speech to text with Groq Whisper, `verbose_json` for segment timings and confidence (SPEC 3.4).
 * [rateLimitBackoff] is empty for live chunks: a newer chunk follows in seconds, so retrying is wasted.
 */
class GroqTranscriber(
    private val client: HttpClient,
    private val apiKey: String,
    private val model: String,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val rateLimitBackoff: List<Duration> = RateLimitBackoff,
) : Transcriber {
    override suspend fun transcribe(audio: File, language: Language): Transcript {
        val bytes = audio.readBytes()
        val response = retryOnRateLimit(rateLimitBackoff) {
            client.submitFormWithBinaryData(
                url = "$baseUrl/audio/transcriptions",
                formData = formData {
                    append("model", model)
                    append("language", language.name.lowercase())
                    append("response_format", "verbose_json")
                    append(
                        "file",
                        bytes,
                        Headers.build {
                            append(HttpHeaders.ContentType, "audio/wav")
                            append(HttpHeaders.ContentDisposition, "filename=\"${audio.name}\"")
                        },
                    )
                },
            ) { bearerAuth(apiKey) }
        }.requireSuccess(PROVIDER)
        return response.body<WhisperResponse>().toTranscript()
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.groq.com/openai/v1"
        private const val PROVIDER = "Groq transcription"
    }
}

@Serializable
data class WhisperResponse(val segments: List<WhisperSegment> = emptyList())

@Serializable
data class WhisperSegment(
    val start: Double,
    val end: Double,
    val text: String,
    @SerialName("avg_logprob") val avgLogprob: Double = 0.0,
    @SerialName("no_speech_prob") val noSpeechProb: Double = 0.0,
)

private const val MS_PER_SECOND = 1_000.0

/** Segments with text get ids `s0`, `s1`, ... in speaking order, the ids the grading prompt quotes. */
fun WhisperResponse.toTranscript(): Transcript = Transcript(
    segments
        .filter { it.text.isNotBlank() }
        .mapIndexed { index, segment ->
            Segment(
                id = "s$index",
                startMs = (segment.start * MS_PER_SECOND).roundToLong(),
                endMs = (segment.end * MS_PER_SECOND).roundToLong(),
                text = segment.text.trim(),
                lowConfidence = LowConfidence.isLowConfidence(segment.avgLogprob, segment.noSpeechProb),
            )
        },
)
