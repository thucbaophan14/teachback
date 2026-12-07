package app.viva.ui

import app.viva.api.VivaApiException
import app.viva.data.RecordingFiles
import app.viva.data.StudentSession
import app.viva.grading.Score
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.FollowUp
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Verdict
import app.viva.student.Calibration
import app.viva.student.PointChange
import app.viva.student.SelfEstimate
import app.viva.student.StepState
import app.viva.ui.join.JoinViewModel
import app.viva.ui.processing.ProcessingViewModel
import app.viva.ui.result.ResultOptions
import app.viva.ui.result.ResultViewModel
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeRepository()
    private val session = StudentSession(MapSettings())

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun joinSavesTheStudent() = runTest(dispatcher) {
        val viewModel = JoinViewModel(repository, session)
        viewModel.onJoinCodeChange("phys26")
        viewModel.onDisplayNameChange("An")
        viewModel.onJoin()
        runCurrent()

        assertTrue(viewModel.state.value.joined)
        assertEquals("st1", session.student?.id)
    }

    @Test
    fun joinShowsTheServerMessage() = runTest(dispatcher) {
        repository.joinResult = Result.failure(VivaApiException("No class has the code ABC."))
        val viewModel = JoinViewModel(repository, session)
        viewModel.onJoinCodeChange("abc")
        viewModel.onDisplayNameChange("An")
        viewModel.onJoin()
        runCurrent()

        assertFalse(viewModel.state.value.joined)
        assertEquals("No class has the code ABC.", viewModel.state.value.error)
        assertNull(session.student)
    }

    @Test
    fun joinNeedsCodeAndName() {
        val viewModel = JoinViewModel(repository, session)
        viewModel.onJoinCodeChange("PHYS26")
        assertFalse(viewModel.state.value.canJoin)
    }

    @Test
    fun processingPollsUntilDone() = runTest(dispatcher) {
        repository.attemptStatuses += listOf(
            attempt("a1", AttemptStatus.TRANSCRIBING),
            attempt("a1", AttemptStatus.GRADING),
            attempt("a1", AttemptStatus.DONE),
        )
        val viewModel = ProcessingViewModel("a1", repository, session)
        runCurrent()
        assertEquals(StepState.ACTIVE, viewModel.state.value.steps[1].second)
        viewModel.onEstimate(SelfEstimate.MOST)

        advanceTimeBy(2_001)
        assertEquals(StepState.ACTIVE, viewModel.state.value.steps[2].second)

        advanceTimeBy(2_001)
        assertTrue(viewModel.state.value.done)
        assertTrue(repository.attemptStatuses.isEmpty())
        assertEquals(SelfEstimate.MOST, session.estimate("a1"))
    }

    @Test
    fun aGradedAttemptWaitsForTheGuessOrASkip() = runTest(dispatcher) {
        repository.attemptStatuses += attempt("a1", AttemptStatus.DONE)
        val viewModel = ProcessingViewModel("a1", repository, session)
        runCurrent()
        assertTrue(viewModel.state.value.isGraded)
        assertFalse(viewModel.state.value.done)

        viewModel.onSkipEstimate()
        assertTrue(viewModel.state.value.done)
        assertNull(session.estimate("a1"))
    }

    @Test
    fun guessesAreForgottenWhenLeavingTheClass() {
        session.saveEstimate("a1", SelfEstimate.SOME)
        assertEquals(SelfEstimate.SOME, session.estimate("a1"))
        session.leaveClass()
        assertNull(session.estimate("a1"))
    }

    @Test
    fun resultComparesWithThePreviousTryAndTheGuess() = runTest(dispatcher) {
        fun graded(id: String, createdAt: Long, vararg verdicts: Verdict): Attempt {
            val results = verdicts.mapIndexed { index, verdict ->
                PointResult("k${index + 1}", verdict, emptyList(), "")
            }
            return attempt(id, AttemptStatus.DONE).copy(
                review = Review(results, emptyList(), "", Score.percent(results)),
                createdAt = createdAt,
            )
        }
        val previous = graded("a0", 1, Verdict.MISSING, Verdict.COVERED)
        val current = graded("a1", 2, Verdict.COVERED, Verdict.COVERED)
        repository.attemptStatuses += current
        repository.attempts = listOf(previous, current)
        val viewModel = ResultViewModel(
            "a1",
            repository,
            SilentPlayer(),
            RecordingFiles(TempAppDirs()),
            FakeSpeaker(),
            ResultOptions(estimate = SelfEstimate.ABOUT_HALF),
        )
        runCurrent()

        val state = viewModel.state.value
        val progress = assertNotNull(state.progress)
        assertEquals(50, progress.previousScore)
        assertEquals(listOf(1), progress.better)
        assertEquals(PointChange.BETTER, state.changes["k1"])
        assertEquals(Calibration.UNDERESTIMATED, state.selfCheck?.calibration)
    }

    @Test
    fun firstTryHasNoComparison() = runTest(dispatcher) {
        repository.attemptStatuses += attempt("a1", AttemptStatus.DONE).copy(
            review = Review(emptyList(), emptyList(), "", 0),
        )
        val viewModel = ResultViewModel("a1", repository, SilentPlayer(), RecordingFiles(TempAppDirs()), FakeSpeaker())
        runCurrent()
        assertNull(viewModel.state.value.progress)
        assertNull(viewModel.state.value.selfCheck)
    }

    @Test
    fun answeredFollowUpOpensScrolledToItOnce() = runTest(dispatcher) {
        repository.attemptStatuses += withFollowUp(attempt("a1", AttemptStatus.DONE))
        val viewModel = ResultViewModel(
            "a1",
            repository,
            SilentPlayer(),
            RecordingFiles(TempAppDirs()),
            FakeSpeaker(),
            ResultOptions(focusFollowUp = true),
        )
        runCurrent()
        assertTrue(viewModel.state.value.scrollToFollowUp)

        viewModel.onScrolledToFollowUp()
        assertFalse(viewModel.state.value.scrollToFollowUp)
    }

    @Test
    fun plainResultDoesNotScroll() = runTest(dispatcher) {
        repository.attemptStatuses += withFollowUp(attempt("a1", AttemptStatus.DONE))
        val viewModel = ResultViewModel("a1", repository, SilentPlayer(), RecordingFiles(TempAppDirs()), FakeSpeaker())
        runCurrent()
        assertFalse(viewModel.state.value.scrollToFollowUp)
    }

    @Test
    fun speakerReadsTheFollowUpAndStopsOnSecondTap() = runTest(dispatcher) {
        repository.attemptStatuses += withFollowUp(attempt("a1", AttemptStatus.DONE))
        val speaker = FakeSpeaker()
        val viewModel = ResultViewModel("a1", repository, SilentPlayer(), RecordingFiles(TempAppDirs()), speaker)
        runCurrent()
        assertTrue(viewModel.state.value.canSpeak)

        viewModel.onSpeakFollowUp()
        runCurrent()
        assertEquals(listOf("Why does it matter?"), speaker.spoken)
        assertTrue(viewModel.state.value.isSpeakingFollowUp)

        viewModel.onSpeakFollowUp()
        runCurrent()
        assertFalse(viewModel.state.value.isSpeakingFollowUp)
        assertEquals(1, speaker.spoken.size)
    }

    @Test
    fun answeringTheFollowUpStopsTheVoice() = runTest(dispatcher) {
        repository.attemptStatuses += withFollowUp(attempt("a1", AttemptStatus.DONE))
        val speaker = FakeSpeaker()
        val viewModel = ResultViewModel("a1", repository, SilentPlayer(), RecordingFiles(TempAppDirs()), speaker)
        runCurrent()
        viewModel.onSpeakFollowUp()
        viewModel.onAnswerFollowUp()
        runCurrent()
        assertFalse(viewModel.state.value.isSpeakingFollowUp)
    }

    @Test
    fun noVoiceHidesTheSpeaker() = runTest(dispatcher) {
        repository.attemptStatuses += withFollowUp(attempt("a1", AttemptStatus.DONE))
        val viewModel = ResultViewModel(
            "a1",
            repository,
            SilentPlayer(),
            RecordingFiles(TempAppDirs()),
            FakeSpeaker(isAvailable = false),
        )
        runCurrent()
        assertFalse(viewModel.state.value.canSpeak)
    }

    private fun withFollowUp(attempt: Attempt) = attempt.copy(
        review = Review(emptyList(), emptyList(), "", 0),
        followUp = FollowUp("Why does it matter?", targetKeyPointId = null, targetAnalogyIndex = null),
    )

    @Test
    fun processingShowsTheServerFailure() = runTest(dispatcher) {
        repository.attemptStatuses += attempt("a1", AttemptStatus.FAILED, errorMessage = "The server restarted.")
        val viewModel = ProcessingViewModel("a1", repository, session)
        runCurrent()

        assertEquals("The server restarted.", viewModel.state.value.failure)
        assertFalse(viewModel.state.value.done)
    }
}
