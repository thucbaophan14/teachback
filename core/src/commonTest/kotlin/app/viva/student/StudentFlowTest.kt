package app.viva.student

import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.Language
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.TopicForStudent
import app.viva.model.TopicMode
import app.viva.model.Verdict
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerUrlTest {
    @Test
    fun addsSchemeAndTrimsSlashes() {
        assertEquals("http://192.168.1.5:8080", normalizeServerUrl(" 192.168.1.5:8080/ "))
    }

    @Test
    fun keepsAnExistingScheme() {
        assertEquals("https://viva.example.org", normalizeServerUrl("https://viva.example.org//"))
    }

    @Test
    fun blankInputGivesTheDefault() {
        assertEquals(DEFAULT_SERVER_URL, normalizeServerUrl("   "))
        assertEquals(ANDROID_EMULATOR_SERVER_URL, normalizeServerUrl("", default = ANDROID_EMULATOR_SERVER_URL))
    }
}

class CountdownTest {
    @Test
    fun startOfRecording() {
        val state = countdown(elapsedMs = 0, timeLimitSec = 240, warnAtSec = 180)
        assertEquals(240_000, state.remainingMs)
        assertFalse(state.isWarning)
        assertFalse(state.isOver)
        assertFalse(state.canStop)
    }

    @Test
    fun stopIsAllowedAfterTwentySeconds() {
        assertFalse(countdown(19_999, 240, 180).canStop)
        assertTrue(countdown(20_000, 240, 180).canStop)
    }

    @Test
    fun turnsAmberAtTheWarningTime() {
        assertFalse(countdown(179_999, 240, 180).isWarning)
        assertTrue(countdown(180_000, 240, 180).isWarning)
    }

    @Test
    fun overAtTheLimitAndRemainingNeverNegative() {
        val state = countdown(250_000, 240, 180)
        assertTrue(state.isOver)
        assertEquals(0, state.remainingMs)
    }
}

class ProcessingStepsTest {
    private fun states(status: AttemptStatus) = processingSteps(status).map { it.second }

    @Test
    fun uploadedAndTranscribingShowTranscribeActive() {
        val expected = listOf(StepState.DONE, StepState.ACTIVE, StepState.PENDING)
        assertEquals(expected, states(AttemptStatus.UPLOADED))
        assertEquals(expected, states(AttemptStatus.TRANSCRIBING))
    }

    @Test
    fun gradingShowsGradeActive() {
        assertEquals(listOf(StepState.DONE, StepState.DONE, StepState.ACTIVE), states(AttemptStatus.GRADING))
    }

    @Test
    fun doneMarksEveryStep() {
        assertEquals(List(3) { StepState.DONE }, states(AttemptStatus.DONE))
    }

    @Test
    fun failedHasNoActiveStep() {
        assertEquals(listOf(StepState.DONE, StepState.PENDING, StepState.PENDING), states(AttemptStatus.FAILED))
    }

    @Test
    fun stepsAreInDisplayOrder() {
        assertEquals(ProcessingStep.entries, processingSteps(AttemptStatus.DONE).map { it.first })
    }
}

class ResultCardsTest {
    private fun point(id: String, verdict: Verdict, override: Verdict? = null) =
        PointResult(id, verdict, evidence = emptyList(), feedback = "", teacherOverride = override)

    @Test
    fun sortsProblemsFirstAndKeepsTopicNumbers() {
        val review = Review(
            pointResults = listOf(
                point("k1", Verdict.COVERED),
                point("k2", Verdict.MISSING),
                point("k3", Verdict.INCORRECT),
                point("k4", Verdict.NEEDS_REVIEW),
                point("k5", Verdict.PARTIAL),
                point("k6", Verdict.COVERED),
            ),
            analogies = emptyList(),
            summary = "",
        )
        val cards = review.cardsForStudent()
        assertEquals(listOf(3, 5, 2, 4, 1, 6), cards.map { it.number })
    }

    @Test
    fun usesTheTeacherOverride() {
        val review = Review(
            pointResults = listOf(point("k1", Verdict.COVERED), point("k2", Verdict.COVERED, Verdict.INCORRECT)),
            analogies = emptyList(),
            summary = "",
        )
        assertEquals(listOf("k2", "k1"), review.cardsForStudent().map { it.result.keyPointId })
    }
}

class StudentProgressTest {
    private fun attempt(topicId: String, status: AttemptStatus, score: Int?) = Attempt(
        id = "$topicId-$score",
        topicId = topicId,
        studentId = "st",
        durationMs = 30_000,
        status = status,
        review = score?.let { Review(emptyList(), emptyList(), "", scorePercent = it) },
        createdAt = 0,
    )

    private fun topic(id: String, mode: TopicMode) = TopicForStudent(id, id, Language.EN, 240, 180, mode)

    @Test
    fun bestScoreCountsOnlyGradedAttempts() {
        val attempts = listOf(
            attempt("t1", AttemptStatus.DONE, 40),
            attempt("t1", AttemptStatus.DONE, 75),
            attempt("t2", AttemptStatus.FAILED, null),
            attempt("t3", AttemptStatus.GRADING, null),
        )
        assertEquals(mapOf("t1" to 75), bestScores(attempts))
    }

    @Test
    fun randomDrawTopicsAreNotInTheList() {
        val topics = listOf(topic("a", TopicMode.STUDENT_CHOOSES), topic("b", TopicMode.RANDOM_DRAW))
        assertEquals(listOf("a"), choosableTopics(topics).map { it.id })
    }

    @Test
    fun drawPicksOnlyRandomDrawTopics() {
        val topics = listOf(topic("a", TopicMode.STUDENT_CHOOSES), topic("b", TopicMode.RANDOM_DRAW))
        repeat(5) { seed -> assertEquals("b", drawTopic(topics, Random(seed))?.id) }
    }

    @Test
    fun drawReturnsNullWithoutRandomDrawTopics() {
        assertNull(drawTopic(listOf(topic("a", TopicMode.STUDENT_CHOOSES))))
    }
}
