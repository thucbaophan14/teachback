package app.viva.ui.ask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.model.AskTutorRequest
import app.viva.model.TutorMessage
import app.viva.model.TutorRole
import app.viva.tutor.questionProblem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AskUiState(
    /** The point the student asks about, as numbered on the result screen; `null` for the whole result. */
    val pointNumber: Int? = null,
    val messages: List<TutorMessage> = emptyList(),
    val draft: String = "",
    val isSending: Boolean = false,
    val error: String? = null,
    /** Today's allowance is used up, so nothing more can be sent until tomorrow. */
    val limitReached: Boolean = false,
) {
    val canSend: Boolean get() = draft.isNotBlank() && !isSending && !limitReached
}

/** Where the chat about a result starts: the attempt, its student, and optionally one key point. */
data class AskTarget(val attemptId: String, val studentId: String, val keyPointId: String?, val pointNumber: Int?)

/** A written chat with the AI tutor about a graded attempt. The conversation lives only on this screen. */
class AskViewModel(private val target: AskTarget, private val repository: VivaRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(AskUiState(pointNumber = target.pointNumber))
    val state: StateFlow<AskUiState> = mutableState.asStateFlow()

    fun onDraftChange(value: String) = mutableState.update { it.copy(draft = value, error = null) }

    fun onSend() {
        val current = state.value
        if (!current.canSend) return
        val question = current.draft.trim()
        questionProblem(question)?.let { problem ->
            mutableState.update { it.copy(error = problem) }
            return
        }
        val request = AskTutorRequest(
            studentId = target.studentId,
            question = question,
            history = current.messages,
            keyPointId = target.keyPointId,
        )
        mutableState.update {
            it.copy(
                messages = it.messages + TutorMessage(TutorRole.STUDENT, question),
                draft = "",
                isSending = true,
                error = null,
            )
        }
        viewModelScope.launch {
            try {
                val reply = repository.askTutor(target.attemptId, request)
                mutableState.update {
                    it.copy(messages = it.messages + TutorMessage(TutorRole.TUTOR, reply.answer), isSending = false)
                }
            } catch (e: VivaApiException) {
                // The question goes back into the field, so the student can send it again.
                mutableState.update {
                    it.copy(
                        messages = it.messages.dropLast(1),
                        draft = question,
                        isSending = false,
                        error = e.message,
                        limitReached = e.statusCode == HTTP_TOO_MANY_REQUESTS,
                    )
                }
            }
        }
    }

    private companion object {
        const val HTTP_TOO_MANY_REQUESTS = 429
    }
}
