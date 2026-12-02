package app.viva.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.audio.AudioFormat
import app.viva.data.RecordingFiles
import app.viva.data.StudentSession
import app.viva.platform.AudioRecorder
import app.viva.platform.Recording
import app.viva.student.Countdown
import app.viva.student.countdown
import app.viva.ui.common.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** The topic fields the recording screen needs. */
data class RecordingTopic(val id: String, val title: String, val timeLimitSec: Int, val warnAtSec: Int)

enum class RecordPhase { STARTING, RECORDING, UPLOADING, FAILED }

data class RecordUiState(
    val title: String,
    val countdown: Countdown,
    val phase: RecordPhase = RecordPhase.STARTING,
    val level: Float = 0f,
    /** A hint or error shown under the timer. */
    val message: String? = null,
    /** The upload failed but the recording is kept, so it can be sent again. */
    val canRetryUpload: Boolean = false,
    val uploadedAttemptId: String? = null,
    val cancelled: Boolean = false,
)

/**
 * Records one explanation and uploads it (SPEC 6.2). Recording starts as soon as the screen opens
 * and stops by itself at the topic's time limit.
 */
class RecordViewModel(
    private val topic: RecordingTopic,
    private val recorder: AudioRecorder,
    private val files: RecordingFiles,
    private val repository: VivaRepository,
    private val session: StudentSession,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        RecordUiState(title = topic.title, countdown = countdown(0, topic.timeLimitSec, topic.warnAtSec)),
    )
    val state: StateFlow<RecordUiState> = mutableState.asStateFlow()

    private var recordingJobs: List<Job> = emptyList()
    private var recording: Recording? = null

    init {
        viewModelScope.launch { startRecording() }
    }

    fun onStop() {
        if (state.value.phase != RecordPhase.RECORDING) return
        if (!state.value.countdown.canStop) {
            val seconds = AudioFormat.MIN_DURATION_MS / MS_PER_SECOND
            mutableState.update { it.copy(message = "Keep going: explain for at least $seconds seconds.") }
            return
        }
        viewModelScope.launch { finish() }
    }

    fun onCancel() {
        stopTicking()
        recorder.cancel()
        mutableState.update { it.copy(cancelled = true) }
    }

    fun onRetryUpload() {
        val finished = recording ?: return
        viewModelScope.launch { upload(finished) }
    }

    override fun onCleared() {
        if (state.value.phase == RecordPhase.RECORDING) recorder.cancel()
    }

    private suspend fun startRecording() {
        try {
            recorder.start(files.currentRecordingPath)
        } catch (e: IllegalStateException) {
            mutableState.update { it.copy(phase = RecordPhase.FAILED, message = e.toUserMessage()) }
            return
        }
        val startedAt = timeSource.markNow()
        mutableState.update { it.copy(phase = RecordPhase.RECORDING) }
        recordingJobs = listOf(
            viewModelScope.launch {
                recorder.levels.collect { level -> mutableState.update { it.copy(level = level) } }
            },
            viewModelScope.launch { tick(startedAt) },
        )
    }

    private suspend fun tick(startedAt: TimeMark) {
        while (true) {
            val now = countdown(startedAt.elapsedNow().inWholeMilliseconds, topic.timeLimitSec, topic.warnAtSec)
            mutableState.update {
                it.copy(countdown = now, message = if (now.canStop) null else it.message)
            }
            if (now.isOver) {
                viewModelScope.launch { finish() }
                return
            }
            delay(TICK_MS)
        }
    }

    private suspend fun finish() {
        stopTicking()
        mutableState.update { it.copy(phase = RecordPhase.UPLOADING, level = 0f, message = null) }
        val finished = recorder.stop()
        recording = finished
        upload(finished)
    }

    private suspend fun upload(finished: Recording) {
        val studentId = session.student?.id ?: return
        mutableState.update { it.copy(phase = RecordPhase.UPLOADING, message = null, canRetryUpload = false) }
        try {
            val attempt = repository.uploadAttempt(topic.id, studentId, files.read(finished.path))
            files.move(finished.path, files.attemptAudioPath(attempt.id))
            mutableState.update { it.copy(uploadedAttemptId = attempt.id) }
        } catch (e: VivaApiException) {
            uploadFailed(e)
        } catch (e: IOException) {
            uploadFailed(e)
        }
    }

    /** The recording stays on disk, so the student can send it again. */
    private fun uploadFailed(error: Exception) {
        mutableState.update {
            it.copy(phase = RecordPhase.FAILED, message = error.toUserMessage(), canRetryUpload = true)
        }
    }

    private fun stopTicking() {
        recordingJobs.forEach { it.cancel() }
        recordingJobs = emptyList()
    }

    private companion object {
        const val TICK_MS = 100L
        const val MS_PER_SECOND = 1_000
    }
}
