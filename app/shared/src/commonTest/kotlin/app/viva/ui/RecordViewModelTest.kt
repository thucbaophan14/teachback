package app.viva.ui

import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.audio.AudioFormat
import app.viva.audio.wavOf
import app.viva.data.RecordingFiles
import app.viva.data.StudentSession
import app.viva.model.AttemptStatus
import app.viva.model.Language
import app.viva.model.OutlineSection
import app.viva.model.Student
import app.viva.model.TopicForStudent
import app.viva.model.TopicMode
import app.viva.ui.record.ExplanationSender
import app.viva.ui.record.FollowUpSender
import app.viva.ui.record.OutlineFollower
import app.viva.ui.record.RecordPhase
import app.viva.ui.record.RecordViewModel
import app.viva.ui.record.RecordingTopic
import app.viva.ui.record.TopicOutlineSource
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
    private val session = StudentSession(MapSettings()).apply { saveStudent(Student("st1", "c1", "An"), "PHYS26") }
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
            topic = RecordingTopic.followUp("a7", "What if the wire is longer?"),
            recorder = recorder,
            files = files,
            sender = FollowUpSender("a7", repository, files),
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

    private val outline = listOf(
        OutlineSection("o1", "Definition", cues = listOf("opposes")),
        OutlineSection("o2", "Length", cues = listOf("longer wire")),
    )

    /** Runs [block] and always cancels the recording, so a failed assertion cannot leave the loops running. */
    private fun outlineTest(block: suspend TestScope.(MutableList<RecordViewModel>) -> Unit) = runTest(dispatcher) {
        val created = mutableListOf<RecordViewModel>()
        try {
            block(created)
        } finally {
            created.forEach { it.onCancel() }
        }
    }

    private fun TestScope.viewModelWithOutline(): RecordViewModel {
        repository.topics = listOf(
            TopicForStudent("t1", "Resistance", Language.EN, 60, 45, TopicMode.STUDENT_CHOOSES, outline),
        )
        val viewModel = RecordViewModel(
            topic,
            recorder,
            files,
            ExplanationSender(topic.id, repository, session, files),
            outline = OutlineFollower(TopicOutlineSource(topic.id, repository, session), files),
            timeSource = clock,
        )
        runCurrent()
        return viewModel
    }

    @Test
    fun outlineIsShownWithTheCursorOnThePartTapped() = outlineTest { created ->
        val viewModel = viewModelWithOutline().also(created::add)
        assertEquals(outline, viewModel.state.value.outline.sections)
        assertEquals(0, viewModel.state.value.outline.progress.current)

        viewModel.onOutlineSection(1)
        runCurrent()
        assertEquals(1, viewModel.state.value.outline.progress.current)
        viewModel.onCancel()
    }

    /** [seconds] of a steady tone at about -18 dB, loud enough to count as speech. */
    private fun speech(seconds: Int) =
        wavOf(ByteArray(AudioFormat.BYTES_PER_SECOND * seconds) { if (it % 2 == 0) 0 else 0x10 })

    @Test
    fun liveTranscriptMovesTheCursor() = outlineTest { created ->
        recorder.audioOnStart = speech(5)
        repository.liveTexts += "and a longer wire has more resistance"
        val viewModel = viewModelWithOutline().also(created::add)

        advanceTimeBy(1_100)
        assertEquals(listOf(0L), repository.liveChunks)
        assertEquals(1, viewModel.state.value.outline.progress.current)
        assertNull(viewModel.state.value.outline.notice)
        viewModel.onCancel()
    }

    @Test
    fun noLiveChunkUntilEnoughAudio() = outlineTest { created ->
        recorder.audioOnStart = wavOf(ByteArray(AudioFormat.BYTES_PER_SECOND * 2))
        val viewModel = viewModelWithOutline().also(created::add)

        advanceTimeBy(3_100)
        assertTrue(repository.liveChunks.isEmpty())
        viewModel.onCancel()
    }

    @Test
    fun silentChunksAreNotSent() = outlineTest { created ->
        recorder.audioOnStart = wavOf(ByteArray(AudioFormat.BYTES_PER_SECOND * 5))
        val viewModel = viewModelWithOutline().also(created::add)

        advanceTimeBy(1_100)
        assertTrue(repository.liveChunks.isEmpty())
        viewModel.onCancel()
    }

    @Test
    fun liveFollowingStopsAfterFailuresInARow() = outlineTest { _ ->
        var calls = 0
        val unreachable = object : VivaRepository by repository {
            override suspend fun liveTranscript(topicId: String, wav: ByteArray, startMs: Long): String {
                calls++
                throw VivaApiException("Live following is not available right now.")
            }
        }
        repository.topics = listOf(
            TopicForStudent("t1", "Resistance", Language.EN, 60, 45, TopicMode.STUDENT_CHOOSES, outline),
        )
        val follower = OutlineFollower(TopicOutlineSource(topic.id, unreachable, session), files)
        follower.load()
        val path = files.attemptAudioPath("live")
        val job = launch { follower.follow(path) }

        // The recording keeps growing by five seconds every check, so there is always a new chunk to send.
        for (seconds in 5..50 step 5) {
            files.write(path, speech(seconds))
            advanceTimeBy(1_100)
        }
        assertEquals(OutlineFollower.MAX_FAILURES, calls)
        assertTrue(job.isCompleted)
        assertNotNull(follower.state.value.notice)
    }

    @Test
    fun withoutAnOutlineSourceThereIsNoOutline() = runTest(dispatcher) {
        val viewModel = startedViewModel()
        assertTrue(viewModel.state.value.outline.sections.isEmpty())
        viewModel.onCancel()
    }

    @Test
    fun failedLiveTranscriptShowsANoticeAndTappingStillWorks() = outlineTest { created ->
        recorder.audioOnStart = speech(5)
        val unreachable = object : VivaRepository by repository {
            override suspend fun liveTranscript(topicId: String, wav: ByteArray, startMs: Long): String =
                throw VivaApiException("Cannot reach the server.")
        }
        repository.topics = listOf(
            TopicForStudent("t1", "Resistance", Language.EN, 60, 45, TopicMode.STUDENT_CHOOSES, outline),
        )
        val viewModel = RecordViewModel(
            topic,
            recorder,
            files,
            ExplanationSender(topic.id, repository, session, files),
            outline = OutlineFollower(TopicOutlineSource(topic.id, unreachable, session), files),
            timeSource = clock,
        ).also(created::add)
        runCurrent()

        advanceTimeBy(1_100)
        assertNotNull(viewModel.state.value.outline.notice)
        viewModel.onOutlineSection(1)
        runCurrent()
        assertEquals(1, viewModel.state.value.outline.progress.current)
        viewModel.onCancel()
    }
}
