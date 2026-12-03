package app.viva.student

import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.FollowUp
import app.viva.model.FollowUpVerdict
import app.viva.model.Language
import app.viva.model.Review
import app.viva.model.TopicForStudent
import app.viva.model.TopicMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HistoryTest {
    private fun topic(id: String, title: String) =
        TopicForStudent(id, title, Language.EN, timeLimitSec = 240, warnAtSec = 180, mode = TopicMode.STUDENT_CHOOSES)

    private fun attempt(
        id: String,
        topicId: String,
        createdAt: Long,
        status: AttemptStatus = AttemptStatus.DONE,
        score: Int? = 50,
    ) = Attempt(
        id = id,
        topicId = topicId,
        studentId = "st1",
        durationMs = 30_000,
        status = status,
        review = score?.let { Review(emptyList(), emptyList(), "", scorePercent = it) },
        createdAt = createdAt,
    )

    @Test
    fun groupsByTopicInTopicOrderNewestFirst() {
        val history = attemptHistory(
            attempts = listOf(
                attempt("a1", "t2", createdAt = 1),
                attempt("a2", "t1", createdAt = 2),
                attempt("a3", "t2", createdAt = 3, score = 80),
            ),
            topics = listOf(topic("t1", "Resistance"), topic("t2", "Momentum")),
        )

        assertEquals(listOf("Resistance", "Momentum"), history.map { it.title })
        val momentum = history[1].entries
        assertEquals(listOf("a3", "a1"), momentum.map { it.attemptId })
        assertEquals(listOf(2, 1), momentum.map { it.number })
        assertEquals(80, momentum.first().scorePercent)
    }

    @Test
    fun unpublishedTopicsComeLastWithAPlaceholderTitle() {
        val history = attemptHistory(
            listOf(attempt("a1", "gone", createdAt = 1), attempt("a2", "t1", createdAt = 2)),
            listOf(topic("t1", "Resistance")),
        )
        assertEquals(listOf("Resistance", UNKNOWN_TOPIC_TITLE), history.map { it.title })
    }

    @Test
    fun onlyGradedAttemptsHaveAScoreAndCanBeOpened() {
        val entries = attemptHistory(
            listOf(
                attempt("a1", "t1", createdAt = 1, status = AttemptStatus.FAILED, score = null),
                attempt("a2", "t1", createdAt = 2, status = AttemptStatus.GRADING, score = null),
                attempt("a3", "t1", createdAt = 3),
            ),
            listOf(topic("t1", "Resistance")),
        ).single().entries

        assertTrue(entries.first().canOpen)
        assertFalse(entries[1].canOpen)
        assertNull(entries[1].scorePercent)
        assertFalse(entries[2].canOpen)
    }

    @Test
    fun showsTheFollowUpVerdict() {
        val answered = FollowUp("q", null, null, answerVerdict = FollowUpVerdict.RESOLVED)
        val entry = attemptHistory(
            listOf(attempt("a1", "t1", createdAt = 1).copy(followUp = answered)),
            listOf(topic("t1", "Resistance")),
        ).single().entries.single()
        assertEquals(FollowUpVerdict.RESOLVED, entry.followUpVerdict)
    }

    @Test
    fun noAttemptsGiveAnEmptyHistory() {
        assertTrue(attemptHistory(emptyList(), listOf(topic("t1", "Resistance"))).isEmpty())
    }
}
