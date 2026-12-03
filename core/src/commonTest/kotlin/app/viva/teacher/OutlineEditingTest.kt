package app.viva.teacher

import app.viva.model.KeyPoint
import app.viva.model.OutlineSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OutlineEditingTest {
    @Test
    fun nextIdFollowsTheHighestNumber() {
        assertEquals("o1", nextOutlineId(emptyList()))
        assertEquals("o4", nextOutlineId(listOf(OutlineSection("o3", "a"), OutlineSection("x", "b"))))
    }

    @Test
    fun splitAndJoinRoundTrip() {
        assertEquals(listOf("phản đảo", "câu đảo"), splitOutlineList(" phản đảo ;; câu đảo ; "))
        assertEquals("phản đảo; câu đảo", joinOutlineList(listOf("phản đảo", "câu đảo")))
    }

    @Test
    fun cleaningDropsEmptySectionsAndFixesIds() {
        val cleaned = listOf(
            OutlineSection("o1", " Definition ", prompts = listOf(" what ", ""), cues = listOf("opposes ")),
            OutlineSection("o1", "Length"),
            OutlineSection("", "   "),
            OutlineSection(" ", "Heat"),
        ).cleanedOutline()
        assertEquals(listOf("o1", "o2", "o3"), cleaned.map { it.id })
        assertEquals(OutlineSection("o1", "Definition", listOf("what"), listOf("opposes")), cleaned.first())
    }

    @Test
    fun warnsWhenASectionHasNoCues() {
        val warnings = OutlineLint.sectionWarnings(OutlineSection("o1", "Definition"), emptyList())
        assertEquals(listOf(OutlineLint.NO_CUES_WARNING), warnings)
    }

    @Test
    fun warnsWhenAPromptGivesTheAnswer() {
        val point = KeyPoint("k1", "Resistance opposes the current.")
        val section = OutlineSection(
            "o1",
            "Definition",
            prompts = listOf("Say that resistance opposes the current"),
            cues = listOf("opposes"),
        )
        assertEquals(listOf(OutlineLint.GIVES_ANSWER_WARNING), OutlineLint.sectionWarnings(section, listOf(point)))
        assertTrue(OutlineLint.sectionWarnings(section.copy(prompts = listOf("What it does")), listOf(point)).isEmpty())
    }
}
