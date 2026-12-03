package app.viva.ui.processing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.data.StudentSession
import app.viva.model.AttemptStatus
import app.viva.student.ProcessingStep
import app.viva.student.SelfEstimate
import app.viva.student.StepState
import app.viva.student.processingSteps
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProcessingUiState(
    val steps: List<Pair<ProcessingStep, StepState>> = processingSteps(AttemptStatus.UPLOADED),
    /** The server could not be reached; polling can be retried. */
    val connectionError: String? = null,
    /** The server gave up on this attempt; the student has to record again. */
    val failure: String? = null,
    /** The attempt is graded. */
    val isGraded: Boolean = false,
    /** The student's guess of their result (SPEC 5.9), asked while waiting. */
    val estimate: SelfEstimate? = null,
    val estimateSkipped: Boolean = false,
) {
    /** Show the result once it is graded and the student has guessed or skipped, so the guess comes first. */
    val done: Boolean get() = isGraded && (estimate != null || estimateSkipped)
}

/**
 * Polls the attempt every 2 seconds until it is graded or failed (SPEC 6.2). Meanwhile the student guesses
 * how much they got right; the guess is kept on the device and compared with the score (SPEC 5.9).
 */
class ProcessingViewModel(
    private val attemptId: String,
    private val repository: VivaRepository,
    private val session: StudentSession,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProcessingUiState(estimate = session.estimate(attemptId)))
    val state: StateFlow<ProcessingUiState> = mutableState.asStateFlow()
    private var polling: Job? = null

    init {
        poll()
    }

    fun onRetry() = poll()

    fun onEstimate(estimate: SelfEstimate) {
        session.saveEstimate(attemptId, estimate)
        mutableState.update { it.copy(estimate = estimate) }
    }

    fun onSkipEstimate() = mutableState.update { it.copy(estimateSkipped = true) }

    private fun poll() {
        polling?.cancel()
        mutableState.update { it.copy(connectionError = null) }
        polling = viewModelScope.launch {
            while (true) {
                val attempt = try {
                    repository.attempt(attemptId)
                } catch (e: VivaApiException) {
                    mutableState.update { it.copy(connectionError = e.message) }
                    return@launch
                }
                mutableState.update {
                    it.copy(
                        steps = processingSteps(attempt.status),
                        isGraded = attempt.status == AttemptStatus.DONE,
                        failure = if (attempt.status == AttemptStatus.FAILED) {
                            attempt.errorMessage ?: DEFAULT_FAILURE
                        } else {
                            null
                        },
                    )
                }
                if (attempt.status.isFinished) return@launch
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private companion object {
        const val POLL_INTERVAL_MS = 2_000L
        const val DEFAULT_FAILURE = "Processing failed. Please record again."
    }
}
