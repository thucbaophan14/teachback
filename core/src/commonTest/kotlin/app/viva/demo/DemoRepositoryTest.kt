package app.viva.demo

import app.viva.api.VivaApiException
import app.viva.audio.AudioFormat
import app.viva.audio.wavHeader
import app.viva.model.AskTutorRequest
import app.viva.model.AttemptStatus
import app.viva.model.Evidence
import app.viva.model.FollowUp
import app.viva.model.FollowUpGrade
import app.viva.model.FollowUpVerdict
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Segment
import app.viva.model.Topic
import app.viva.model.Transcript
import app.viva.model.Verdict
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class DemoRepositoryTest {
    private val demoTopic = DemoTopic(
        topic = Topic(
            id = "t1",
            classId = "demo-class",
            title = "Resistance",
            language = Language.EN,
            sourceText = "",
            keyPoints = listOf(KeyPoint("k1", "a"), KeyPoint("k2", "b")),
        ),
        transcript = Transcript(listOf(Segment("s0", 2_000, 6_000, "Resistance opposes the current.", false))),
        review = Review(
            pointResults = listOf(
                PointResult("k1", Verdict.COVERED, listOf(Evidence("s0", "opposes the current")), "Good."),
                PointResult("k2", Verdict.COVERED, listOf(Evidence("s0", "invented words")), "Good."),
            ),
            analogies = emptyList(),
            summary = "Summary",
        ),
        followUp = FollowUp("Why?", targetKeyPointId = "k2", targetAnalogyIndex = null),
        followUpAnswer = FollowUpGrade(FollowUpVerdict.RESOLVED, "Well fixed."),
    )
    private val clock = TestTimeSource()
    private var loads = 0
    private val repository = DemoRepository(
        loadTopics = {
            loads++
            listOf(demoTopic)
        },
        timeSource = clock,
    )

    private fun wav(seconds: Int): ByteArray {
        val dataBytes = seconds.toLong() * AudioFormat.BYTES_PER_SECOND
        return wavHeader(dataBytes) + ByteArray(dataBytes.toInt())
    }

    @Test
    fun topicsAreShownWithoutKeyPointsAndLoadedOnce() = runTest {
        assertEquals(listOf("Resistance"), repository.studentTopics("demo-class").map { it.title })
        repository.studentTopics("demo-class")
        assertEquals(1, loads)
    }

    @Test
    fun attemptMovesThroughTheStepsToThePreparedResult() = runTest {
        val id = repository.uploadAttempt("t1", "demo-student", wav(25)).id
        assertEquals(AttemptStatus.TRANSCRIBING, repository.attempt(id).status)

        clock += 2.seconds
        assertEquals(AttemptStatus.GRADING, repository.attempt(id).status)

        clock += 2.seconds
        val done = repository.attempt(id)
        assertEquals(AttemptStatus.DONE, done.status)
        assertEquals(25_000, done.durationMs)
        assertEquals("Why?", done.followUp?.question)
    }

    @Test
    fun tutorSaysItNeedsAServer() = runTest {
        val id = repository.uploadAttempt("t1", "demo-student", wav(25)).id
        val reply = repository.askTutor(id, AskTutorRequest(studentId = "demo-student", question = "Why?"))
        assertEquals(DemoRepository.DEMO_TUTOR_ANSWER, reply.answer)
    }

    @Test
    fun preparedResultIsValidatedAndScoredBySharedCode() = runTest {
        val id = repository.uploadAttempt("t1", "demo-student", wav(25)).id
        clock += 5.seconds
        val review = assertNotNull(repository.attempt(id).review)

        // The invented quote is rejected, so k2 becomes MISSING: 1 of 2 points covered.
        assertEquals(Verdict.MISSING, review.pointResults[1].verdict)
        assertEquals(50, review.scorePercent)
        assertEquals(2_000, review.pointResults[0].evidence.single().startMs)
    }

    @Test
    fun aSecondTryShowsProgressOnTheFollowUpTarget() = runTest {
        val first = repository.uploadAttempt("t1", "demo-student", wav(25)).id
        val second = repository.uploadAttempt("t1", "demo-student", wav(25)).id
        clock += 5.seconds
        val before = assertNotNull(repository.attempt(first).review)
        val after = assertNotNull(repository.attempt(second).review)

        // k2 was MISSING (invented quote); the follow-up targets it, so the second try has it PARTIAL.
        assertEquals(Verdict.PARTIAL, after.pointResults[1].verdict)
        assertEquals(75, after.scorePercent)
        assertEquals(50, before.scorePercent)
    }

    @Test
    fun liveTranscriptGivesThePreparedWordsOfThatMoment() = runTest {
        assertEquals("Resistance opposes the current.", repository.liveTranscript("t1", wav(4), startMs = 0))
        assertEquals("", repository.liveTranscript("t1", wav(4), startMs = 8_000))
    }

    @Test
    fun recordingIsKeptForPlayback() = runTest {
        val audio = wav(21)
        val id = repository.uploadAttempt("t1", "demo-student", audio).id
        assertEquals(audio.size, repository.attemptAudio(id).size)
    }

    @Test
    fun historyListsTheStudentsAttempts() = runTest {
        repository.uploadAttempt("t1", "demo-student", wav(25))
        repository.uploadAttempt("t1", "someone-else", wav(25))
        assertEquals(1, repository.studentAttempts("demo-student").size)
    }

    @Test
    fun rejectsShortRecordingsAndNonWav() = runTest {
        assertFailsWith<VivaApiException> { repository.uploadAttempt("t1", "demo-student", wav(5)) }
        assertFailsWith<VivaApiException> { repository.uploadAttempt("t1", "demo-student", byteArrayOf(1, 2, 3)) }
    }

    @Test
    fun followUpAnswerGetsThePreparedGradeOnceTheAttemptIsDone() = runTest {
        val id = repository.uploadAttempt("t1", "demo-student", wav(25)).id
        assertFailsWith<VivaApiException> { repository.answerFollowUp(id, wav(25)) }

        clock += 5.seconds
        assertFailsWith<VivaApiException> { repository.answerFollowUp(id, wav(5)) }
        val answered = assertNotNull(repository.answerFollowUp(id, wav(25)).followUp)
        assertEquals(FollowUpVerdict.RESOLVED, answered.answerVerdict)
        assertEquals("Well fixed.", answered.answerFeedback)
        assertEquals(FollowUpVerdict.RESOLVED, repository.attempt(id).followUp?.answerVerdict)
    }

    @Test
    fun unknownTopicOrAttemptIsNotFound() = runTest {
        assertEquals(
            404,
            assertFailsWith<VivaApiException> {
                repository.uploadAttempt("nope", "s", wav(25))
            }.statusCode,
        )
        assertEquals(404, assertFailsWith<VivaApiException> { repository.attempt("nope") }.statusCode)
    }
}
