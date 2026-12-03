package app.viva.grading

import app.viva.model.AnalogyCheck
import app.viva.model.FollowUp
import app.viva.model.FollowUpGrade
import app.viva.model.FollowUpVerdict
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Topic
import app.viva.model.Transcript
import app.viva.model.Verdict
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FollowUpTargetTest {
    private val topic = Topic(
        id = "t1",
        classId = "c1",
        title = "Electric resistance",
        language = Language.EN,
        sourceText = "",
        keyPoints = listOf(KeyPoint("k1", "Current is the same everywhere in a series circuit.")),
    )
    private val analogy = AnalogyCheck(
        quote = "resistance is like a dam",
        segmentId = "s2",
        mappings = emptyList(),
        breaksDownAt = "A dam stops the flow; a resistor does not.",
        breakMatters = true,
        revealedMisconception = "Current is used up.",
    )
    private val review = Review(
        pointResults = listOf(
            PointResult("k1", Verdict.INCORRECT, emptyList(), "You said the current gets smaller."),
        ),
        analogies = listOf(analogy),
        summary = "",
    )

    @Test
    fun keyPointTargetIncludesStatementAndVerdict() {
        val text = followUpTarget(FollowUp("q", "k1", null), topic, review)
        assertEquals(
            "Key point [k1]: Current is the same everywhere in a series circuit.\n" +
                "Verdict on the first explanation: INCORRECT. You said the current gets smaller.",
            text,
        )
    }

    @Test
    fun keyPointTargetUsesTheTeacherOverride() {
        val overridden = review.copy(
            pointResults = review.pointResults.map {
                it.copy(teacherOverride = Verdict.PARTIAL)
            },
        )
        assertTrue("PARTIAL" in followUpTarget(FollowUp("q", "k1", null), topic, overridden))
    }

    @Test
    fun analogyTargetIncludesTheBreak() {
        val text = followUpTarget(FollowUp("q", null, 0), topic, review)
        assertEquals(
            "The student's analogy: \"resistance is like a dam\"\n" +
                "Where it breaks down: A dam stops the flow; a resistor does not.\n" +
                "Misconception it revealed: Current is used up.",
            text,
        )
    }

    @Test
    fun unknownTargetFallsBackToTheTopic() {
        assertEquals(
            "The topic \"Electric resistance\" as a whole.",
            followUpTarget(FollowUp("q", "k9", 4), topic, review),
        )
    }

    @Test
    fun answeredFillsTranscriptVerdictAndFeedback() {
        val question = FollowUp("q", "k1", null)
        assertFalse(question.isAnswered)
        val transcript = Transcript(emptyList())
        val answered = question.answered(transcript, FollowUpGrade(FollowUpVerdict.RESOLVED, "Right."))
        assertTrue(answered.isAnswered)
        assertEquals(FollowUpVerdict.RESOLVED, answered.answerVerdict)
        assertEquals("Right.", answered.answerFeedback)
        assertEquals(transcript, answered.answerTranscript)
    }
}
