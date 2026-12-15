package app.viva.server.ai

import app.viva.model.FollowUp
import app.viva.model.FollowUpGrade
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.Review
import app.viva.model.Topic
import app.viva.model.Transcript
import org.slf4j.LoggerFactory
import java.time.LocalDate
import java.time.ZoneOffset

/** Counts paid Claude calls per UTC day, so a public demo server cannot run up a bill. */
class DailyCallBudget(private val limit: Int, private val today: () -> LocalDate = { LocalDate.now(ZoneOffset.UTC) }) {
    private var day = today()
    private var used = 0

    /** True while today's budget has at least one call left. */
    @Synchronized
    fun hasCallsLeft(): Boolean {
        rollOver()
        return used < limit
    }

    /** Takes one call from today's budget. Returns false, and takes nothing, when none is left. */
    @Synchronized
    fun tryTake(): Boolean {
        rollOver()
        if (used >= limit) return false
        used++
        return true
    }

    private fun rollOver() {
        val now = today()
        if (now != day) {
            day = now
            used = 0
        }
    }
}

/** Today's budget of Claude calls is spent; the tutor is unavailable until tomorrow (UTC). */
class AiBudgetSpentException : Exception("The daily Claude call budget is spent")

/**
 * Live AI that falls back to [fallback] (mock mode) once today's [budget] of Claude calls is spent.
 * Transcription only checks the budget, so a recording that starts on mock is also graded on mock.
 */
fun AiServices.withDailyBudget(fallback: AiServices, budget: DailyCallBudget): AiServices {
    val live = this
    return AiServices(
        transcriber = { audio, language ->
            (if (budget.hasCallsLeft()) live.transcriber else fallback.transcriber).transcribe(audio, language)
        },
        liveTranscriber = { topic, audio, startMs ->
            val transcriber = if (budget.hasCallsLeft()) live.liveTranscriber else fallback.liveTranscriber
            transcriber.transcribeLive(topic, audio, startMs)
        },
        grader = BudgetedGrader(live.grader, fallback.grader, budget),
        // A made-up answer to a real question would mislead the student, so the tutor has no mock fallback.
        tutor = { prompt -> if (budget.tryTake()) live.tutor.answer(prompt) else throw AiBudgetSpentException() },
        // Speech to text is not a Claude call, so voice feedback is transcribed whatever the budget.
        voiceNoteTranscriber = live.voiceNoteTranscriber,
    )
}

private class BudgetedGrader(
    private val live: Grader,
    private val fallback: Grader,
    private val budget: DailyCallBudget,
) : Grader {
    private val log = LoggerFactory.getLogger(BudgetedGrader::class.java)

    private fun pick(): Grader = if (budget.tryTake()) {
        live
    } else {
        log.warn("Daily Claude call budget is spent, answering with mock AI until tomorrow (UTC)")
        fallback
    }

    override suspend fun grade(topic: Topic, transcript: Transcript): Review = pick().grade(topic, transcript)

    override suspend fun followUpQuestion(topic: Topic, review: Review): FollowUp =
        pick().followUpQuestion(topic, review)

    override suspend fun gradeFollowUp(
        topic: Topic,
        question: String,
        target: String,
        answer: Transcript,
    ): FollowUpGrade = pick().gradeFollowUp(topic, question, target, answer)

    override suspend fun extractKeyPoints(sourceText: String, language: Language): List<KeyPoint> =
        pick().extractKeyPoints(sourceText, language)
}
