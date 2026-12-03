package app.viva.audio

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LiveChunksTest {
    private val second = AudioFormat.BYTES_PER_SECOND.toLong()

    @Test
    fun waitsForEnoughNewAudio() {
        assertNull(nextLiveChunk(availableBytes = 3 * second, sentBytes = 0, minMs = 4_000, maxMs = 12_000))
    }

    @Test
    fun sendsEverythingNewWhenItFits() {
        val chunk = nextLiveChunk(availableBytes = 9 * second, sentBytes = 4 * second, minMs = 4_000, maxMs = 12_000)
        assertEquals(4 * second until 9 * second, chunk)
    }

    @Test
    fun skipsOldAudioWhenFarBehind() {
        val chunk = nextLiveChunk(availableBytes = 30 * second, sentBytes = 0, minMs = 4_000, maxMs = 12_000)
        assertEquals(18 * second until 30 * second, chunk)
    }

    @Test
    fun keepsWholeSamples() {
        val chunk = nextLiveChunk(availableBytes = 5 * second + 1, sentBytes = 0, minMs = 4_000, maxMs = 12_000)
        assertEquals(0L until 5 * second, chunk)
    }

    @Test
    fun wavOfWrapsSamplesInAHeader() {
        val pcm = ByteArray(AudioFormat.BYTES_PER_SECOND) { 7 }
        val wav = wavOf(pcm)
        assertEquals(1_000, WavInfo.parse(wav)?.durationMs)
        assertContentEquals(pcm, wav.copyOfRange(44, wav.size))
    }

    @Test
    fun pcmDuration() {
        assertEquals(2_500, pcmDurationMs(5 * second / 2))
    }
}
