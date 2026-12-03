package app.viva.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.data.StudentSession
import app.viva.student.TopicHistory
import app.viva.student.attemptHistory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val topics: List<TopicHistory> = emptyList(),
)

/** Past attempts per topic with their scores (SPEC 6.2). */
class HistoryViewModel(private val repository: VivaRepository, private val session: StudentSession) : ViewModel() {
    private val mutableState = MutableStateFlow(HistoryUiState())
    val state: StateFlow<HistoryUiState> = mutableState.asStateFlow()

    init {
        load()
    }

    fun load() {
        val student = session.student ?: return
        mutableState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val topics = repository.studentTopics(student.classId)
                val attempts = repository.studentAttempts(student.id)
                mutableState.update { it.copy(isLoading = false, topics = attemptHistory(attempts, topics)) }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }
}
