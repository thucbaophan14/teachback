package app.viva.audio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WavInfoTest {
    private fun wav(seconds: Int): ByteArray {
        val data = ByteArray(AudioFormat.BYTES_PER_SECOND * seconds)
        return wavHeader(data.size.toLong()) + data
    }

    @Test
    fun parsesHeaderWrittenByWavHeader() {
        val info = assertNotNull(WavInfo.parse(wav(seconds = 3)))
        assertEquals(16_000, info.sampleRate)
        assertEquals(1, info.channels)
        assertEquals(16, info.bitsPerSample)
        assertEquals(3_000, info.durationMs)
        assertTrue(info.isRequiredFormat)
    }

    @Test
    fun skipsUnknownChunksBeforeData() {
        val plain = wav(seconds = 1)
        // Insert an odd-sized "FLLR" chunk (padded to even) between "fmt " and "data".
        val extra = "FLLR".encodeToByteArray() + byteArrayOf(3, 0, 0, 0) + byteArrayOf(0, 0, 0, 0)
        val bytes = plain.copyOfRange(0, 36) + extra + plain.copyOfRange(36, plain.size)
        assertEquals(1_000, assertNotNull(WavInfo.parse(bytes)).durationMs)
    }

    @Test
    fun missingDataSizeUsesRestOfFile() {
        val bytes = wav(seconds = 2)
        for (i in 40 until 44) bytes[i] = 0
        assertEquals(2_000, assertNotNull(WavInfo.parse(bytes)).durationMs)
    }

    @Test
    fun otherFormatIsReportedAsNotRequired() {
        val bytes = wav(seconds = 1)
        bytes[24] = 0x44 // 44100 Hz = 0xAC44
        bytes[25] = 0xAC.toByte()
        assertFalse(assertNotNull(WavInfo.parse(bytes)).isRequiredFormat)
    }

    @Test
    fun rejectsNonWavInput() {
        assertNull(WavInfo.parse(ByteArray(0)))
        assertNull(WavInfo.parse("not a wav file at all, just text".encodeToByteArray()))
    }

    @Test
    fun rejectsCompressedWav() {
        val bytes = wav(seconds = 1)
        bytes[20] = 3 // IEEE float instead of PCM
        assertNull(WavInfo.parse(bytes))
    }

    @Test
    fun dataOffsetOfAPlainHeader() {
        assertEquals(44, WavInfo.dataOffset(wavHeader(0)))
    }

    @Test
    fun dataOffsetSkipsPaddingChunks() {
        val header = wavHeader(0)
        val filler = "FLLR".encodeToByteArray() + byteArrayOf(10, 0, 0, 0) + ByteArray(10)
        val padded = header.copyOfRange(0, 36) + filler + header.copyOfRange(36, 44)
        assertEquals(44 + filler.size, WavInfo.dataOffset(padded))
    }

    @Test
    fun noDataOffsetBeforeTheDataChunkIsWritten() {
        assertNull(WavInfo.dataOffset(wavHeader(0).copyOfRange(0, 30)))
        assertNull(WavInfo.dataOffset("not a wav file".encodeToByteArray()))
    }
}
