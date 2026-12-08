package app.viva.server.ai

import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class CoolingLiveTranscriberTest {
    private val clock = TestTimeSource()
    private val audio = File("unused.wav")
    private var calls = 0
    private var failing = true

    private val cooling = CoolingLiveTranscriber(
        live = { _, _, _ ->
            calls++
            if (failing) throw AiProviderException("Groq transcription returned HTTP 401") else "text"
        },
        pause = 1.minutes,
        timeSource = clock,
    )

    @Test
    fun aFailurePausesCallsUntilThePauseEnds() = runTest {
        assertFailsWith<AiProviderException> { cooling.transcribeLive(topic, audio, 0) }
        assertFailsWith<AiProviderException> { cooling.transcribeLive(topic, audio, 0) }
        clock += 59.seconds
        assertFailsWith<AiProviderException> { cooling.transcribeLive(topic, audio, 0) }
        assertEquals(1, calls)

        failing = false
        clock += 1.seconds
        assertEquals("text", cooling.transcribeLive(topic, audio, 0))
        assertEquals(2, calls)
    }

    @Test
    fun successesNeverPause() = runTest {
        failing = false
        repeat(3) { assertEquals("text", cooling.transcribeLive(topic, audio, 0)) }
        assertEquals(3, calls)
    }
}
