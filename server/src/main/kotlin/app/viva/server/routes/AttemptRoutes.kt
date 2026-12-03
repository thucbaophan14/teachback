package app.viva.server.routes

import app.viva.audio.AudioFormat
import app.viva.audio.WavInfo
import app.viva.model.ApiPaths
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.TopicStatus
import app.viva.playback.formatMs
import app.viva.server.ai.AiProviderException
import app.viva.server.pipeline.AttemptProcessor
import app.viva.server.storage.Repositories
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.log
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.utils.io.toByteArray

/** Upload limit for the multipart body: the WAV limit plus room for the form fields. */
private const val MULTIPART_LIMIT = AudioFormat.MAX_UPLOAD_BYTES + 64 * 1024

private val WavContentType = ContentType("audio", "wav")

/** A follow-up answer may run 5 s over its 60 s limit (SPEC 7). */
private const val FOLLOW_UP_MAX_MS = AudioFormat.FOLLOW_UP_LIMIT_SEC * 1_000L + AudioFormat.TIME_LIMIT_SLACK_MS

fun Route.attemptRoutes(
    repos: Repositories,
    processor: AttemptProcessor,
    clock: () -> Long = System::currentTimeMillis,
) {
    post("/attempts") {
        var topicId: String? = null
        var studentId: String? = null
        var audio: ByteArray? = null
        call.receiveMultipart(formFieldLimit = MULTIPART_LIMIT).forEachPart { part ->
            when (part) {
                is PartData.FormItem -> when (part.name) {
                    ApiPaths.PART_TOPIC_ID -> topicId = part.value
                    ApiPaths.PART_STUDENT_ID -> studentId = part.value
                }

                is PartData.FileItem -> if (part.name == ApiPaths.PART_AUDIO) audio = part.provider().toByteArray()

                else -> Unit
            }
            part.release()
        }

        val topic = topicId?.let(repos.topics::byId)?.takeIf { it.status == TopicStatus.PUBLISHED }
            ?: notFound("Topic not found.")
        val student = studentId?.let(repos.classes::studentById) ?: notFound("Student not found. Join the class again.")
        val bytes = audio ?: badRequest("The recording is missing.")
        val durationMs = validateRecording(
            bytes,
            maxDurationMs =
            topic.timeLimitSec * 1_000L + AudioFormat.TIME_LIMIT_SLACK_MS,
        )

        val attempt = Attempt(
            id = newId(),
            topicId = topic.id,
            studentId = student.id,
            durationMs = durationMs,
            status = AttemptStatus.UPLOADED,
            createdAt = clock(),
        )
        repos.attempts.audioFile(attempt.id).writeBytes(bytes)
        repos.attempts.save(attempt)
        processor.submit(attempt.id)
        call.respond(attempt)
    }

    get("/attempts/{id}") {
        call.respond(repos.attempts.byId(call.parameters["id"].orEmpty()) ?: notFound("Attempt not found."))
    }

    get("/attempts/{id}/audio") {
        val attempt = repos.attempts.byId(call.parameters["id"].orEmpty()) ?: notFound("Attempt not found.")
        val file = repos.attempts.audioFile(attempt.id)
        if (!file.exists()) notFound("Recording not found.")
        call.response.headers.append("Content-Type", WavContentType.toString())
        call.respondFile(file)
    }

    get("/students/{id}/attempts") {
        call.respond(repos.attempts.byStudent(call.parameters["id"].orEmpty()))
    }

    followUpRoute(repos, processor)
}

/** `POST /attempts/{id}/follow-up`: transcribes and grades the answer before responding (SPEC 7). */
private fun Route.followUpRoute(repos: Repositories, processor: AttemptProcessor) {
    post("/attempts/{id}/follow-up") {
        val attempt = repos.attempts.byId(call.parameters["id"].orEmpty()) ?: notFound("Attempt not found.")
        if (attempt.status != AttemptStatus.DONE || attempt.followUp == null) {
            badRequest("This attempt has no follow-up question yet.")
        }
        var audio: ByteArray? = null
        call.receiveMultipart(formFieldLimit = MULTIPART_LIMIT).forEachPart { part ->
            if (part is PartData.FileItem && part.name == ApiPaths.PART_AUDIO) audio = part.provider().toByteArray()
            part.release()
        }
        val bytes = audio ?: badRequest("The recording is missing.")
        validateRecording(bytes, maxDurationMs = FOLLOW_UP_MAX_MS)
        repos.attempts.followUpAudioFile(attempt.id).writeBytes(bytes)
        val graded = try {
            processor.gradeFollowUp(attempt.id)
        } catch (e: AiProviderException) {
            call.application.log.error("Follow-up for attempt ${attempt.id} failed", e)
            throw ApiException(
                HttpStatusCode.BadGateway,
                "We could not check your answer. Please try again in a minute.",
            )
        }
        call.respond(graded)
    }
}

/** Checks size, format and length (SPEC 3.2, 7) and returns the duration in milliseconds. */
fun validateRecording(bytes: ByteArray, maxDurationMs: Long): Long {
    if (bytes.size > AudioFormat.MAX_UPLOAD_BYTES) badRequest("The recording is larger than 25 MB.")
    val info = WavInfo.parse(bytes) ?: badRequest("The recording is not a WAV file.")
    if (!info.isRequiredFormat) badRequest("The recording must be WAV, 16 kHz, mono, 16-bit.")
    if (info.durationMs < AudioFormat.MIN_DURATION_MS) {
        badRequest("The recording is too short (${formatMs(info.durationMs)}). Speak for at least 20 seconds.")
    }
    if (info.durationMs > maxDurationMs) badRequest("The recording is longer than the time limit.")
    return info.durationMs
}
