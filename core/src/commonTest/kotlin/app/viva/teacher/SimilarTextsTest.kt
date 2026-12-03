package app.viva.teacher

import kotlin.test.Test
import kotlin.test.assertEquals

class SimilarTextsTest {
    @Test
    fun contentWordsDropFunctionWordsAndEndings() {
        assertEquals(setOf("current", "us", "up", "resistor"), contentWords("The current is used up by resistors."))
        assertEquals(contentWords("A resistor uses up the current"), contentWords("Current is used up by a resistor"))
    }

    @Test
    fun vietnameseWordsKeepTheirDiacritics() {
        assertEquals(setOf("nhiệt", "độ", "lượng"), contentWords("Nhiệt độ là lượng nhiệt"))
    }

    @Test
    fun similarWordingsFormOneGroupLedByTheMostFrequent() {
        val groups = groupSimilarTexts(
            listOf(
                "The resistor uses up the current." to "a1",
                "Current is used up by a resistor." to "a2",
                "Current is used up by a resistor." to "a3",
                "Voltage flows through the wire." to "a4",
            ),
        )
        assertEquals(2, groups.size)
        assertEquals(
            listOf("Current is used up by a resistor.", "The resistor uses up the current."),
            groups.first().wordings,
        )
        assertEquals(listOf("a2", "a3", "a1"), groups.first().items)
        assertEquals(listOf("a4"), groups.last().items)
    }

    @Test
    fun differentIdeasStayApart() {
        val groups = groupSimilarTexts(
            listOf(
                "Temperature is the amount of heat." to 1,
                "Heat always flows from cold to hot." to 2,
            ),
        )
        assertEquals(2, groups.size)
    }

    @Test
    fun orderOfEntriesDoesNotChangeTheGroups() {
        val entries = listOf(
            "Momentum is always conserved." to "a1",
            "Momentum is conserved always, even with friction." to "a2",
            "Momentum is always conserved." to "a3",
        )
        assertEquals(
            groupSimilarTexts(entries).map {
                it.wordings
            },
            groupSimilarTexts(entries.reversed()).map { it.wordings },
        )
    }

    @Test
    fun negatedWordingsStayApart() {
        val groups = groupSimilarTexts(listOf("Current is used up." to 1, "Current isn't used up." to 2))
        assertEquals(2, groups.size)
        assertEquals(
            2,
            groupSimilarTexts(listOf("Dòng điện bị tiêu hao." to 1, "Dòng điện không bị tiêu hao." to 2)).size,
        )
    }

    @Test
    fun blankTextsAreIgnored() {
        assertEquals(emptyList(), groupSimilarTexts(listOf("  " to 1)))
    }
}
