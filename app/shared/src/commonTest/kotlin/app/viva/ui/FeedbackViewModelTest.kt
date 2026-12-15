package app.viva.ui

import app.viva.api.VivaApiException
import app.viva.data.RecordingFiles
import app.viva.model.FeedbackRating
import app.viva.model.FeedbackSubject
import app.viva.platform.MicPermission
import app.viva.ui.feedback.FeedbackTarget
import app.viva.ui.feedback.FeedbackViewModel
import app.viva.ui.feedback.VoicePhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FeedbackViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeRepository()
    private val recorder = FakeRecorder()
    private val files = RecordingFiles(TempAppDirs())
    private var micAllowed = true

    private fun viewModel(rating: FeedbackRating? = null) = FeedbackViewModel(
        FeedbackTarget("a1", "st1", FeedbackSubject.GRADING, rating),
        repository,
        recorder,
        MicPermission { micAllowed },
        files,
    )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun aRatingIsNeededBeforeSending() {
        val viewModel = viewModel()
        assertFalse(viewModel.state.value.canSend)
        viewModel.onRating(FeedbackRating.PARTLY)
        assertTrue(viewModel.state.value.canSend)
    }

    @Test
    fun writtenFeedbackIsSentWithTheRatingTappedOnTheResult() = runTest(dispatcher) {
        val viewModel = viewModel(rating = FeedbackRating.NO)
        viewModel.onTextChange("  Point 6 is right.  ")
        viewModel.onSend()
        runCurrent()

        val (request, voice) = repository.sentFeedback.single()
        assertEquals(FeedbackRating.NO, request.rating)
        assertEquals(FeedbackSubject.GRADING, request.subject)
        assertEquals("st1", request.studentId)
        assertEquals("Point 6 is right.", request.text)
        assertNull(voice)
        assertTrue(viewModel.state.value.sent)
    }

    @Test
    fun aVoiceNoteIsRecordedAndSent() = runTest(dispatcher) {
        val viewModel = viewModel(rating = FeedbackRating.YES)
        viewModel.onRecordVoice()
        runCurrent()
        assertEquals(VoicePhase.RECORDING, viewModel.state.value.voicePhase)
        assertFalse(viewModel.state.value.canSend)

        viewModel.onStopVoice()
        runCurrent()
        assertEquals(VoicePhase.RECORDED, viewModel.state.value.voicePhase)
        viewModel.onSend()
        runCurrent()

        assertContentEquals(byteArrayOf(1, 2, 3), assertNotNull(repository.sentFeedback.single().second))
    }

    @Test
    fun aDeletedVoiceNoteIsNotSent() = runTest(dispatcher) {
        val viewModel = viewModel(rating = FeedbackRating.YES)
        viewModel.onRecordVoice()
        runCurrent()
        viewModel.onStopVoice()
        runCurrent()
        viewModel.onDeleteVoice()
        viewModel.onSend()
        runCurrent()

        assertNull(repository.sentFeedback.single().second)
    }

    @Test
    fun withoutTheMicrophoneTheStudentCanStillWrite() = runTest(dispatcher) {
        micAllowed = false
        val viewModel = viewModel(rating = FeedbackRating.YES)
        viewModel.onRecordVoice()
        runCurrent()

        assertEquals(VoicePhase.NONE, viewModel.state.value.voicePhase)
        assertNotNull(viewModel.state.value.error)
        assertFalse(recorder.started)
    }

    @Test
    fun aFailedSendKeepsWhatWasWritten() = runTest(dispatcher) {
        repository.feedbackError = VivaApiException("Cannot reach the server.")
        val viewModel = viewModel(rating = FeedbackRating.PARTLY)
        viewModel.onTextChange("Too strict.")
        viewModel.onSend()
        runCurrent()

        assertFalse(viewModel.state.value.sent)
        assertEquals("Too strict.", viewModel.state.value.text)
        assertEquals("Cannot reach the server.", viewModel.state.value.error)
    }
}
