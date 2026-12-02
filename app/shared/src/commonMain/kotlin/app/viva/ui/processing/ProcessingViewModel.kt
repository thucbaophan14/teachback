package app.viva.ui.processing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.model.AttemptStatus
import app.viva.student.ProcessingStep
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
    val done: Boolean = false,
)

/** Polls the attempt every 2 seconds until it is graded or failed (SPEC 6.2). */
class ProcessingViewModel(private val attemptId: String, private val repository: VivaRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(ProcessingUiState())
    val state: StateFlow<ProcessingUiState> = mutableState.asStateFlow()
    private var polling: Job? = null

    init {
        poll()
    }

    fun onRetry() = poll()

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
                        done = attempt.status == AttemptStatus.DONE,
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
