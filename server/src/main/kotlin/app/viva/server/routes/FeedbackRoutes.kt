package app.viva.server.routes

import app.viva.audio.AudioFormat
import app.viva.audio.WavInfo
import app.viva.feedback.FEEDBACK_VOICE_LIMIT_SEC
import app.viva.feedback.FEEDBACK_VOICE_MIN_MS
import app.viva.feedback.feedbackProblem
import app.viva.model.ApiPaths
import app.viva.model.FeedbackEntry
import app.viva.model.FeedbackSubject
import app.viva.model.SendFeedbackRequest
import app.viva.model.StudentFeedback
import app.viva.model.VivaJson
import app.viva.server.ai.AiProviderException
import app.viva.server.ai.Transcriber
import app.viva.server.storage.Repositories
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.log
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.utils.io.toByteArray
import kotlinx.serialization.SerializationException

/** Tutor messages shown with each piece of tutor feedback. */
private const val TUTOR_MESSAGES_PER_FEEDBACK = 6

/** A voice note may run a few seconds over its limit, like other recordings. */
private const val VOICE_MAX_MS = FEEDBACK_VOICE_LIMIT_SEC * 1_000L + AudioFormat.TIME_LIMIT_SLACK_MS

private const val MULTIPART_LIMIT = AudioFormat.MAX_UPLOAD_BYTES + 64 * 1024

/**
 * Student feedback on the grading and the tutor, and the teacher's list of it. [transcriber] turns voice
 * notes into text; it is `null` in mock mode, where the fixture transcript would not match the note.
 */
fun Route.feedbackRoutes(
    repos: Repositories,
    transcriber: Transcriber?,
    clock: () -> Long = System::currentTimeMillis,
) {
    post("/attempts/{id}/feedback") {
        val attempt = repos.attempts.byId(call.parameters["id"].orEmpty()) ?: notFound("Attempt not found.")
        val (request, voice) = call.receiveFeedback()
        if (request.studentId != attempt.studentId) notFound("Attempt not found.")
        val text = request.text.trim()
        feedbackProblem(request.rating, text)?.let(::badRequest)
        voice?.let(::checkVoice)
        val topic = repos.topics.byId(attempt.topicId) ?: notFound("Topic not found.")

        val id = newId()
        val transcript = if (voice != null && transcriber != null) {
            val file = repos.feedback.audioFile(id).apply { writeBytes(voice) }
            try {
                transcriber.transcribe(file, topic.language).segments.joinToString(" ") { it.text.trim() }
            } catch (e: AiProviderException) {
                // The voice note is kept; the teacher just sees no text for it.
                call.application.log.warn("Could not transcribe feedback $id", e)
                null
            }
        } else {
            voice?.let { repos.feedback.audioFile(id).writeBytes(it) }
            null
        }
        val feedback = StudentFeedback(
            id = id,
            attemptId = attempt.id,
            topicId = attempt.topicId,
            studentId = attempt.studentId,
            subject = request.subject,
            rating = request.rating,
            text = text,
            hasVoice = voice != null,
            voiceTranscript = transcript,
            createdAt = clock(),
        )
        repos.feedback.save(feedback)
        call.respond(feedback)
    }

    get("/topics/{id}/feedback") {
        val topic = repos.topics.byId(call.parameters["id"].orEmpty()) ?: notFound("Topic not found.")
        call.requireTeacherOf(repos, topic.classId)
        val names = repos.classes.studentsInClass(topic.classId).associate { it.id to it.displayName }
        call.respond(
            repos.feedback.byTopic(topic.id).map { feedback ->
                FeedbackEntry(
                    feedback = feedback,
                    displayName = names[feedback.studentId].orEmpty(),
                    tutorMessages = if (feedback.subject == FeedbackSubject.TUTOR) {
                        repos.tutorLog.before(feedback.attemptId, feedback.createdAt, TUTOR_MESSAGES_PER_FEEDBACK)
                    } else {
                        emptyList()
                    },
                )
            },
        )
    }
}

/** The JSON part and the optional voice note of a feedback upload. */
private suspend fun RoutingCall.receiveFeedback(): Pair<SendFeedbackRequest, ByteArray?> {
    var json: String? = null
    var voice: ByteArray? = null
    receiveMultipart(formFieldLimit = MULTIPART_LIMIT).forEachPart { part ->
        when (part) {
            is PartData.FormItem -> if (part.name == ApiPaths.PART_FEEDBACK) json = part.value
            is PartData.FileItem -> if (part.name == ApiPaths.PART_AUDIO) voice = part.provider().toByteArray()
            else -> Unit
        }
        part.release()
    }
    val request = try {
        VivaJson.decodeFromString(SendFeedbackRequest.serializer(), json ?: badRequest("The feedback is missing."))
    } catch (_: SerializationException) {
        badRequest("The feedback is not valid.")
    }
    return request to voice
}

/** Same format as every recording (SPEC 3.2), from one second to the voice note limit. */
private fun checkVoice(bytes: ByteArray) {
    if (bytes.size > AudioFormat.MAX_UPLOAD_BYTES) badRequest("The voice note is larger than 25 MB.")
    val info = WavInfo.parse(bytes) ?: badRequest("The voice note is not a WAV file.")
    if (!info.isRequiredFormat) badRequest("The voice note must be WAV, 16 kHz, mono, 16-bit.")
    if (info.durationMs < FEEDBACK_VOICE_MIN_MS) badRequest("The voice note is too short.")
    if (info.durationMs > VOICE_MAX_MS) badRequest("The voice note is longer than $FEEDBACK_VOICE_LIMIT_SEC seconds.")
}
