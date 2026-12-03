package app.viva.server

import app.viva.model.ApiPaths
import app.viva.model.LiveTranscript
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.statement.HttpResponse
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LiveRoutesTest {
    private suspend fun HttpClient.live(
        audio: ByteArray,
        startMs: Long,
        topicId: String = DEMO_TOPIC_ID,
    ): HttpResponse = submitFormWithBinaryData(
        url = "${ApiPaths.PREFIX}/topics/$topicId/live-transcript",
        formData = formData {
            append(ApiPaths.PART_START_MS, startMs.toString())
            append(
                ApiPaths.PART_AUDIO,
                audio,
                Headers.build {
                    append(HttpHeaders.ContentType, "audio/wav")
                    append(HttpHeaders.ContentDisposition, "filename=\"live.wav\"")
                },
            )
        },
    )

    @Test
    fun mockModeFollowsTheOutlineByTime() = vivaTest { client ->
        val first = client.live(silentWav(seconds = 4), startMs = 0).body<LiveTranscript>()
        assertTrue("opposes" in first.text)
        val later = client.live(silentWav(seconds = 4), startMs = 21_000).body<LiveTranscript>()
        assertTrue("longer" in later.text)
    }

    @Test
    fun rejectsLongChunksAndUnknownTopics() = vivaTest { client ->
        assertEquals(HttpStatusCode.BadRequest, client.live(silentWav(seconds = 31), startMs = 0).status)
        assertEquals(HttpStatusCode.BadRequest, client.live(byteArrayOf(1, 2, 3), startMs = 0).status)
        assertEquals(HttpStatusCode.NotFound, client.live(silentWav(seconds = 4), startMs = 0, topicId = "nope").status)
    }
}
