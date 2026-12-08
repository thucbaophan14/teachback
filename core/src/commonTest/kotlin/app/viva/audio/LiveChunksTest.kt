package app.viva.audio

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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

    @Test
    fun silenceAndNoiseFloorAreSilent() {
        assertTrue(isSilentPcm16(ByteArray(AudioFormat.BYTES_PER_SECOND)))
        // Samples of 1 are about -90 dB, well under the threshold.
        assertTrue(isSilentPcm16(ByteArray(AudioFormat.BYTES_PER_SECOND) { if (it % 2 == 0) 1 else 0 }))
    }

    @Test
    fun speechLevelIsNotSilent() {
        // 4096 = 0x1000, about -18 dB.
        assertFalse(isSilentPcm16(ByteArray(AudioFormat.BYTES_PER_SECOND) { if (it % 2 == 0) 0 else 0x10 }))
    }
}
