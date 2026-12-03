package app.viva.server

import app.viva.audio.AudioFormat
import app.viva.audio.wavHeader
import app.viva.model.ApiPaths
import app.viva.model.VivaJson
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.statement.HttpResponse
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import kotlin.time.Duration

const val DEMO_JOIN_CODE = "PHYS26"
const val DEMO_CLASS_ID = "demo-class"
const val DEMO_TOPIC_ID = "topic-electric-resistance"
const val DEMO_TEACHER_TOKEN = "demo-teacher-token"

fun vivaTest(block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) = testApplication {
    val dataDir = Files.createTempDirectory("viva-test").toFile()
    application { module(ServerConfig(dataDir = dataDir, mockStepDelay = Duration.ZERO)) }
    val client = createClient {
        install(ContentNegotiation) { json(VivaJson) }
    }
    try {
        block(client)
    } finally {
        dataDir.deleteRecursively()
    }
}

/** A silent 16 kHz mono 16-bit WAV file. */
fun silentWav(seconds: Int): ByteArray {
    val data = ByteArray(AudioFormat.BYTES_PER_SECOND * seconds)
    return wavHeader(data.size.toLong()) + data
}

suspend fun HttpClient.uploadAttempt(
    studentId: String,
    audio: ByteArray,
    topicId: String = DEMO_TOPIC_ID,
): HttpResponse = submitFormWithBinaryData(
    url = "${ApiPaths.PREFIX}/attempts",
    formData = formData {
        append(ApiPaths.PART_TOPIC_ID, topicId)
        append(ApiPaths.PART_STUDENT_ID, studentId)
        append(
            ApiPaths.PART_AUDIO,
            audio,
            Headers.build {
                append(HttpHeaders.ContentType, "audio/wav")
                append(HttpHeaders.ContentDisposition, "filename=\"attempt.wav\"")
            },
        )
    },
)

suspend fun HttpClient.answerFollowUp(attemptId: String, audio: ByteArray): HttpResponse = submitFormWithBinaryData(
    url = "${ApiPaths.PREFIX}/attempts/$attemptId/follow-up",
    formData = formData {
        append(
            ApiPaths.PART_AUDIO,
            audio,
            Headers.build {
                append(HttpHeaders.ContentType, "audio/wav")
                append(HttpHeaders.ContentDisposition, "filename=\"follow-up.wav\"")
            },
        )
    },
)
