package app.viva.student

import app.viva.model.OutlineSection
import kotlin.test.Test
import kotlin.test.assertEquals

class OutlineTrackerTest {
    private val outline = listOf(
        OutlineSection("o1", "Phép và", cues = listOf("phép và", "cả hai vế")),
        OutlineSection("o2", "Phép hoặc", cues = listOf("phép hoặc", "bao hàm")),
        OutlineSection("o3", "Phủ định", cues = listOf("phủ định", "trái nghĩa")),
    )
    private val start = OutlineProgress.start(outline)

    @Test
    fun startsOnTheFirstSection() {
        assertEquals(OutlineProgress(current = 0, reached = setOf(0)), start)
    }

    @Test
    fun noOutlineHasNoCursor() {
        val empty = OutlineProgress.start(emptyList())
        assertEquals(-1, empty.current)
        assertEquals(-1, OutlineTracker.heard(emptyList(), empty, "phép và").current)
    }

    @Test
    fun movesToTheSectionWhoseCuesWereSaid() {
        val progress = OutlineTracker.heard(outline, start, "Còn phép hoặc là hoặc bao hàm, cả hai đúng vẫn đúng.")
        assertEquals(1, progress.current)
        assertEquals(setOf(0, 1), progress.reached)
    }

    @Test
    fun ignoresCaseAndPunctuation() {
        assertEquals(2, OutlineTracker.heard(outline, start, "PHỦ ĐỊNH, không phải TRÁI-NGHĨA!").current)
    }

    @Test
    fun staysWhenNothingMatches() {
        val progress = OutlineTracker.heard(outline, start, "ờ thì là vậy đó")
        assertEquals(0, progress.current)
    }

    @Test
    fun matchesWholeWordsOnly() {
        // "phép vào" must not count as the cue "phép và".
        val atOr = OutlineTracker.jumpTo(outline, start, 1)
        assertEquals(1, OutlineTracker.heard(outline, atOr, "đưa phép vào đây").current)
    }

    @Test
    fun onATiePrefersTheCurrentSection() {
        val atOr = OutlineTracker.jumpTo(outline, start, 1)
        assertEquals(1, OutlineTracker.heard(outline, atOr, "phép và với phép hoặc").current)
    }

    @Test
    fun onATieAwayFromTheCurrentSectionPrefersTheNextOneAhead() {
        assertEquals(1, OutlineTracker.heard(outline, start, "phép hoặc rồi phủ định").current)
    }

    @Test
    fun canGoBackWhenTheStudentReturnsToAnEarlierPart() {
        val atNot = OutlineTracker.jumpTo(outline, start, 2)
        val back = OutlineTracker.heard(outline, atNot, "quay lại phép và một chút")
        assertEquals(0, back.current)
        assertEquals(setOf(0, 2), back.reached)
    }

    @Test
    fun aCueSplitAcrossTwoChunksStillMatches() {
        val first = OutlineTracker.heard(outline, start, "bây giờ tới phép")
        assertEquals(0, first.current)
        assertEquals(1, OutlineTracker.heard(outline, first, "hoặc nhé").current)
    }

    @Test
    fun jumpOutsideTheOutlineChangesNothing() {
        assertEquals(start, OutlineTracker.jumpTo(outline, start, 3))
        assertEquals(start, OutlineTracker.jumpTo(outline, start, -1))
    }
}
