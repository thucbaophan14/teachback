package app.viva.ui.feedback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.FeedbackSender
import app.viva.api.VivaApiException
import app.viva.data.RecordingFiles
import app.viva.feedback.FEEDBACK_VOICE_LIMIT_SEC
import app.viva.feedback.FEEDBACK_VOICE_MIN_MS
import app.viva.feedback.feedbackProblem
import app.viva.model.FeedbackRating
import app.viva.model.FeedbackSubject
import app.viva.model.SendFeedbackRequest
import app.viva.platform.AudioRecorder
import app.viva.platform.MicPermission
import app.viva.ui.common.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlin.time.TimeSource

enum class VoicePhase { NONE, RECORDING, RECORDED }

data class FeedbackUiState(
    val subject: FeedbackSubject,
    val rating: FeedbackRating? = null,
    val text: String = "",
    val voicePhase: VoicePhase = VoicePhase.NONE,
    /** Length of the voice note so far, or of the recorded one. */
    val voiceSeconds: Int = 0,
    val isSending: Boolean = false,
    val error: String? = null,
    val sent: Boolean = false,
) {
    val canSend: Boolean get() = rating != null && !isSending && voicePhase != VoicePhase.RECORDING
}

/** What the feedback is about: an attempt of a student, its grading or its tutor chat. */
data class FeedbackTarget(
    val attemptId: String,
    val studentId: String,
    val subject: FeedbackSubject,
    /** Chosen already on the result screen, so one tap there is enough. */
    val rating: FeedbackRating? = null,
)

/** The student rates the grading or the tutor, and may add written text or a voice note of up to a minute. */
class FeedbackViewModel(
    private val target: FeedbackTarget,
    private val sender: FeedbackSender,
    private val recorder: AudioRecorder,
    private val micPermission: MicPermission,
    private val files: RecordingFiles,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : ViewModel() {
    private val mutableState = MutableStateFlow(FeedbackUiState(subject = target.subject, rating = target.rating))
    val state: StateFlow<FeedbackUiState> = mutableState.asStateFlow()
    private var timer: Job? = null

    fun onRating(rating: FeedbackRating) = mutableState.update { it.copy(rating = rating, error = null) }

    fun onTextChange(value: String) = mutableState.update { it.copy(text = value, error = null) }

    fun onRecordVoice() {
        if (state.value.voicePhase == VoicePhase.RECORDING) return
        viewModelScope.launch {
            if (!micPermission.request()) {
                mutableState.update { it.copy(error = "Allow the microphone to record a voice note.") }
                return@launch
            }
            try {
                recorder.start(files.currentRecordingPath)
            } catch (e: IllegalStateException) {
                mutableState.update { it.copy(error = e.toUserMessage()) }
                return@launch
            }
            mutableState.update { it.copy(voicePhase = VoicePhase.RECORDING, voiceSeconds = 0, error = null) }
            timer = viewModelScope.launch { tick() }
        }
    }

    fun onStopVoice() {
        if (state.value.voicePhase != VoicePhase.RECORDING) return
        viewModelScope.launch { stopVoice() }
    }

    /** The file stays until the next recording overwrites it; it is just not sent. */
    fun onDeleteVoice() {
        mutableState.update { it.copy(voicePhase = VoicePhase.NONE, voiceSeconds = 0) }
    }

    fun onSend() {
        val current = state.value
        val text = current.text.trim()
        val problem = feedbackProblem(current.rating, text)
        val rating = current.rating
        when {
            !current.canSend || rating == null -> Unit
            problem != null -> mutableState.update { it.copy(error = problem) }
            else -> send(current, rating, text)
        }
    }

    private fun send(current: FeedbackUiState, rating: FeedbackRating, text: String) {
        mutableState.update { it.copy(isSending = true, error = null) }
        viewModelScope.launch {
            try {
                val voice = if (current.voicePhase ==
                    VoicePhase.RECORDED
                ) {
                    files.read(files.currentRecordingPath)
                } else {
                    null
                }
                sender.sendFeedback(
                    target.attemptId,
                    SendFeedbackRequest(target.studentId, target.subject, rating, text),
                    voice,
                )
                mutableState.update { it.copy(isSending = false, sent = true) }
            } catch (e: VivaApiException) {
                sendFailed(e)
            } catch (e: IOException) {
                sendFailed(e)
            }
        }
    }

    override fun onCleared() {
        if (state.value.voicePhase == VoicePhase.RECORDING) recorder.cancel()
    }

    private suspend fun tick() {
        val startedAt = timeSource.markNow()
        while (true) {
            val seconds = startedAt.elapsedNow().inWholeSeconds.toInt()
            mutableState.update { it.copy(voiceSeconds = seconds) }
            if (seconds >= FEEDBACK_VOICE_LIMIT_SEC) {
                viewModelScope.launch { stopVoice() }
                return
            }
            delay(TICK_MS)
        }
    }

    /** A note shorter than a second is dropped, as it is almost always a mis-tap. */
    private suspend fun stopVoice() {
        timer?.cancel()
        timer = null
        val recording = recorder.stop()
        if (recording.durationMs in 1 until FEEDBACK_VOICE_MIN_MS) {
            onDeleteVoice()
            mutableState.update { it.copy(error = "The voice note was too short. Hold on a little longer.") }
            return
        }
        mutableState.update { it.copy(voicePhase = VoicePhase.RECORDED) }
    }

    private fun sendFailed(error: Exception) =
        mutableState.update { it.copy(isSending = false, error = error.toUserMessage()) }

    private companion object {
        const val TICK_MS = 250L
    }
}
