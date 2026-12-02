package app.viva.playback

import app.viva.model.Evidence
import app.viva.model.Segment
import app.viva.model.Transcript
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackTest {
    private val transcript = Transcript(
        listOf(
            Segment("s0", 500, 3_000, "first", lowConfidence = false),
            Segment("s1", 72_000, 80_000, "second", lowConfidence = false),
        ),
    )

    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("01:13", formatMs(73_400))
        assertEquals("00:00", formatMs(0))
        assertEquals("00:59", formatMs(59_999))
        assertEquals("04:00", formatMs(240_000))
        assertEquals("61:01", formatMs(3_661_000))
    }

    @Test
    fun negativeDurationsAreClampedToZero() {
        assertEquals("00:00", formatMs(-5_000))
    }

    @Test
    fun windowIsPaddedByOneSecond() {
        assertEquals(PlaybackWindow(71_000, 81_000), playbackWindow(Evidence("s1", "second"), transcript))
    }

    @Test
    fun windowNeverStartsBeforeZero() {
        assertEquals(PlaybackWindow(0, 4_000), playbackWindow(Evidence("s0", "first"), transcript))
    }

    @Test
    fun windowUsesSegmentStartNotModelTime() {
        assertEquals(71_000, playbackWindow(Evidence("s1", "second", startMs = 5), transcript).fromMs)
    }

    @Test
    fun unknownSegmentPlaysFromEvidenceToEnd() {
        assertEquals(PlaybackWindow(9_000, null), playbackWindow(Evidence("s9", "x", startMs = 10_000), transcript))
    }
}
