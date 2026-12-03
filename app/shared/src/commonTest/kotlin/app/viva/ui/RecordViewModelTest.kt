package app.viva.ui

import app.viva.api.VivaApiException
import app.viva.data.RecordingFiles
import app.viva.data.StudentSession
import app.viva.model.AttemptStatus
import app.viva.model.Student
import app.viva.ui.record.ExplanationSender
import app.viva.ui.record.FollowUpSender
import app.viva.ui.record.RecordPhase
import app.viva.ui.record.RecordViewModel
import app.viva.ui.record.RecordingTopic
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class RecordViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeRepository()
    private val recorder = FakeRecorder()
    private val files = RecordingFiles(TempAppDirs())
    private val clock = TestTimeSource()
    private val session = StudentSession(MapSettings()).apply { saveStudent(Student("st1", "c1", "An")) }
    private val topic = RecordingTopic(id = "t1", title = "Resistance", timeLimitSec = 60, warnAtSec = 45)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.startedViewModel(): RecordViewModel {
        val viewModel =
            RecordViewModel(
                topic,
                recorder,
                files,
                ExplanationSender(topic.id, repository, session, files),
                timeSource = clock,
            )
        runCurrent()
        return viewModel
    }

    /** Moves the wall clock used for the countdown and lets the 100 ms ticker see it. */
    private fun TestScope.elapse(seconds: Int) {
        clock += seconds.seconds
        advanceTimeBy(150)
    }

    @Test
    fun startsRecordingWhenOpened() = runTest(dispatcher) {
        val viewModel = startedViewModel()
        assertTrue(recorder.started)
        assertEquals(RecordPhase.RECORDING, viewModel.state.value.phase)
        // The countdown ticks until the recording ends; cancel so the test dispatcher can go idle.
        viewModel.onCancel()
    }

    @Test
    fun stopBeforeTwentySecondsKeepsRecording() = runTest(dispatcher) {
        val viewModel = startedViewModel()
        elapse(10)
        viewModel.onStop()
        runCurrent()

        assertEquals(RecordPhase.RECORDING, viewModel.state.value.phase)
        assertNotNull(viewModel.state.value.message)
        assertTrue(repository.uploads.isEmpty())
        viewModel.onCancel()
    }

    @Test
    fun stopAfterTwentySecondsUploads() = runTest(dispatcher) {
        val viewModel = startedViewModel()
        elapse(25)
        viewModel.onStop()
        runCurrent()

        assertEquals("a1", viewModel.state.value.uploadedAttemptId)
        assertEquals(listOf<Byte>(1, 2, 3), repository.uploads.single().toList())
        assertTrue(files.exists(files.attemptAudioPath("a1")))
    }

    @Test
    fun stopsByItselfAtTheTimeLimit() = runTest(dispatcher) {
        val viewModel = startedViewModel()
        elapse(61)
        runCurrent()

        assertEquals("a1", viewModel.state.value.uploadedAttemptId)
    }

    @Test
    fun failedUploadCanBeRetried() = runTest(dispatcher) {
        repository.uploadError = VivaApiException("Cannot reach the server.")
        val viewModel = startedViewModel()
        elapse(25)
        viewModel.onStop()
        runCurrent()
        assertEquals(RecordPhase.FAILED, viewModel.state.value.phase)
        assertTrue(viewModel.state.value.canRetryUpload)

        repository.uploadError = null
        viewModel.onRetryUpload()
        runCurrent()
        assertEquals("a1", viewModel.state.value.uploadedAttemptId)
    }

    @Test
    fun microphoneErrorIsShown() = runTest(dispatcher) {
        recorder.startError = IllegalStateException("The microphone could not be started.")
        val viewModel = startedViewModel()

        assertEquals(RecordPhase.FAILED, viewModel.state.value.phase)
        assertEquals("The microphone could not be started.", viewModel.state.value.message)
        assertNull(viewModel.state.value.uploadedAttemptId)
    }

    @Test
    fun followUpAnswerIsSentToItsAttemptWithTheQuestionShown() = runTest(dispatcher) {
        repository.followUpResult = Result.success(attempt("a7", AttemptStatus.DONE))
        val viewModel = RecordViewModel(
            topic = RecordingTopic.followUp("a7"),
            recorder = recorder,
            files = files,
            sender = FollowUpSender("a7", repository, files),
            prompt = "What if the wire is longer?",
            timeSource = clock,
        )
        runCurrent()
        assertEquals("What if the wire is longer?", viewModel.state.value.prompt)
        assertEquals(60_000, viewModel.state.value.countdown.remainingMs)

        elapse(61)
        runCurrent()

        assertEquals("a7", viewModel.state.value.uploadedAttemptId)
        assertEquals(1, repository.followUpUploads.size)
        assertTrue(repository.uploads.isEmpty())
        assertTrue(files.exists(files.followUpAudioPath("a7")))
    }

    @Test
    fun uploadWithoutAJoinedStudentFails() = runTest(dispatcher) {
        val viewModel = RecordViewModel(
            topic = topic,
            recorder = recorder,
            files = files,
            sender = ExplanationSender(topic.id, repository, StudentSession(MapSettings()), files),
            timeSource = clock,
        )
        runCurrent()
        elapse(25)
        viewModel.onStop()
        runCurrent()

        assertEquals(RecordPhase.FAILED, viewModel.state.value.phase)
        assertTrue(repository.uploads.isEmpty())
    }
}
