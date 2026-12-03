package app.viva.server.routes

import app.viva.audio.WavInfo
import app.viva.model.ApiPaths
import app.viva.model.LiveTranscript
import app.viva.model.TopicStatus
import app.viva.server.ai.AiProviderException
import app.viva.server.ai.LiveTranscriber
import app.viva.server.storage.Repositories
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.log
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.utils.io.toByteArray
import java.io.File

/** A live chunk is a few seconds; anything longer is not one. */
private const val MAX_LIVE_CHUNK_MS = 30_000L
private const val LIVE_MULTIPART_LIMIT = 2L * 1024 * 1024

/**
 * `POST /topics/{id}/live-transcript`: transcribes a chunk of a recording in progress so the app can
 * follow the student through the outline. Nothing is stored; the full recording is graded later.
 */
fun Route.liveRoutes(repos: Repositories, transcriber: LiveTranscriber) {
    post("/topics/{id}/live-transcript") {
        val topic = repos.topics.byId(call.parameters["id"].orEmpty())
            ?.takeIf { it.status == TopicStatus.PUBLISHED }
            ?: notFound("Topic not found.")
        var startMs: Long? = null
        var audio: ByteArray? = null
        call.receiveMultipart(formFieldLimit = LIVE_MULTIPART_LIMIT).forEachPart { part ->
            when (part) {
                is PartData.FormItem -> if (part.name == ApiPaths.PART_START_MS) startMs = part.value.toLongOrNull()
                is PartData.FileItem -> if (part.name == ApiPaths.PART_AUDIO) audio = part.provider().toByteArray()
                else -> Unit
            }
            part.release()
        }
        val bytes = audio ?: badRequest("The audio is missing.")
        val info =
            WavInfo.parse(bytes)?.takeIf { it.isRequiredFormat }
                ?: badRequest("The audio must be WAV, 16 kHz, mono, 16-bit.")
        if (info.durationMs > MAX_LIVE_CHUNK_MS) badRequest("A live chunk must be shorter than 30 seconds.")

        val file = File.createTempFile("live-", ".wav")
        val text = try {
            file.writeBytes(bytes)
            transcriber.transcribeLive(topic, file, startMs ?: 0)
        } catch (e: AiProviderException) {
            call.application.log.warn("Live transcription failed", e)
            throw ApiException(HttpStatusCode.BadGateway, "Live following is not available right now.")
        } finally {
            file.delete()
        }
        call.respond(LiveTranscript(text))
    }
}
