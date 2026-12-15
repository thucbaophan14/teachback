package app.viva.api

import app.viva.model.ApiPaths
import app.viva.model.AskTutorRequest
import app.viva.model.Attempt
import app.viva.model.HealthResponse
import app.viva.model.JoinClassRequest
import app.viva.model.LiveTranscript
import app.viva.model.SendFeedbackRequest
import app.viva.model.Student
import app.viva.model.StudentFeedback
import app.viva.model.TopicForStudent
import app.viva.model.TutorReply
import app.viva.model.VivaJson
import io.ktor.client.request.forms.FormBuilder
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders

/** [VivaRepository] backed by the REST API (SPEC 7). */
class VivaApiClient(private val http: ApiHttp) : VivaRepository {
    override suspend fun health(): HealthResponse = http.request { get(http.url("/health")) }

    override suspend fun joinClass(joinCode: String, displayName: String): Student = http.request {
        post(http.url("/classes/join")) { jsonBody(JoinClassRequest(joinCode = joinCode, displayName = displayName)) }
    }

    override suspend fun studentTopics(classId: String): List<TopicForStudent> =
        http.request { get(http.url("/classes/$classId/topics")) }

    override suspend fun uploadAttempt(topicId: String, studentId: String, wav: ByteArray): Attempt = http.request {
        submitFormWithBinaryData(
            url = http.url("/attempts"),
            formData = formData {
                append(ApiPaths.PART_TOPIC_ID, topicId)
                append(ApiPaths.PART_STUDENT_ID, studentId)
                appendWav(wav, "recording.wav")
            },
        )
    }

    override suspend fun attempt(attemptId: String): Attempt = http.request { get(http.url("/attempts/$attemptId")) }

    override suspend fun attemptAudio(attemptId: String): ByteArray =
        http.request { get(http.url("/attempts/$attemptId/audio")) }

    override suspend fun studentAttempts(studentId: String): List<Attempt> =
        http.request { get(http.url("/students/$studentId/attempts")) }

    override suspend fun liveTranscript(topicId: String, wav: ByteArray, startMs: Long): String =
        http.request<LiveTranscript> {
            submitFormWithBinaryData(
                url = http.url("/topics/$topicId/live-transcript"),
                formData = formData {
                    append(ApiPaths.PART_START_MS, startMs.toString())
                    appendWav(wav, "live.wav")
                },
            )
        }.text

    override suspend fun answerFollowUp(attemptId: String, wav: ByteArray): Attempt = http.request {
        submitFormWithBinaryData(
            url = http.url("/attempts/$attemptId/follow-up"),
            formData = formData { appendWav(wav, "follow-up.wav") },
        )
    }

    override suspend fun askTutor(attemptId: String, request: AskTutorRequest): TutorReply =
        http.request { post(http.url("/attempts/$attemptId/ask")) { jsonBody(request) } }

    override suspend fun sendFeedback(
        attemptId: String,
        request: SendFeedbackRequest,
        voice: ByteArray?,
    ): StudentFeedback = http.request {
        submitFormWithBinaryData(
            url = http.url("/attempts/$attemptId/feedback"),
            formData = formData {
                append(ApiPaths.PART_FEEDBACK, VivaJson.encodeToString(SendFeedbackRequest.serializer(), request))
                voice?.let { appendWav(it, "feedback.wav") }
            },
        )
    }

    private fun FormBuilder.appendWav(wav: ByteArray, fileName: String) = append(
        ApiPaths.PART_AUDIO,
        wav,
        Headers.build {
            append(HttpHeaders.ContentType, WAV_CONTENT_TYPE)
            append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
        },
    )

    private companion object {
        const val WAV_CONTENT_TYPE = "audio/wav"
    }
}
