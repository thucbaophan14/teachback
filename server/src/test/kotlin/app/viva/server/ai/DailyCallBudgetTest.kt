package app.viva.server.ai

import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.Transcript
import kotlinx.coroutines.runBlocking
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration

class DailyCallBudgetTest {
    private var today = LocalDate.of(2026, 12, 7)

    @Test
    fun budgetStopsAtTheLimitAndResetsTheNextDay() {
        val budget = DailyCallBudget(limit = 2) { today }
        assertTrue(budget.tryTake())
        assertTrue(budget.hasCallsLeft())
        assertTrue(budget.tryTake())
        assertFalse(budget.hasCallsLeft())
        assertFalse(budget.tryTake())

        today = today.plusDays(1)
        assertTrue(budget.hasCallsLeft())
        assertTrue(budget.tryTake())
    }

    @Test
    fun aiFallsBackToMockOnceTheBudgetIsSpent() = runBlocking {
        val mock = MockAi(Duration.ZERO)
        val fallback = AiServices(transcriber = mock, grader = mock, liveTranscriber = mock, tutor = mock)
        val liveKeyPoints = listOf(KeyPoint(id = "", statement = "live"))
        val liveTranscript = Transcript(segments = emptyList())
        val live = AiServices(
            transcriber = { _, _ -> liveTranscript },
            grader = object : Grader by mock {
                override suspend fun extractKeyPoints(sourceText: String, language: Language) = liveKeyPoints
            },
            liveTranscriber = { _, _, _ -> "live" },
            tutor = { TutorAnswer("live", 1, 1) },
        )
        val ai = live.withDailyBudget(fallback, DailyCallBudget(limit = 1) { today })

        assertEquals(liveTranscript, ai.transcriber.transcribe(File("unused.wav"), Language.EN))
        assertEquals(liveKeyPoints, ai.grader.extractKeyPoints("source", Language.EN))
        assertEquals(mock.extractKeyPoints("source", Language.EN), ai.grader.extractKeyPoints("source", Language.EN))
        assertEquals(
            mock.transcribe(File("unused.wav"), Language.EN),
            ai.transcriber.transcribe(File("unused.wav"), Language.EN),
        )
    }

    @Test
    fun tutorStopsInsteadOfFallingBackOnceTheBudgetIsSpent() = runBlocking {
        val mock = MockAi(Duration.ZERO)
        val fallback = AiServices(transcriber = mock, grader = mock, liveTranscriber = mock, tutor = mock)
        val live = AiServices(mock, mock, mock, tutor = { TutorAnswer("live", 1, 1) })
        val ai = live.withDailyBudget(fallback, DailyCallBudget(limit = 1) { today })
        val prompt = TutorPrompt("Resistance", system = "", history = emptyList(), question = "Why?")

        assertEquals("live", ai.tutor.answer(prompt).text)
        assertFailsWith<AiBudgetSpentException> { ai.tutor.answer(prompt) }
        Unit
    }
}
