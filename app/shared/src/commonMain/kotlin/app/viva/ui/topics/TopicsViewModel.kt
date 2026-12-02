package app.viva.ui.topics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.data.StudentSession
import app.viva.model.TopicForStudent
import app.viva.model.TopicMode
import app.viva.student.bestScores
import app.viva.student.choosableTopics
import app.viva.student.drawTopic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TopicRow(val topic: TopicForStudent, val bestScore: Int?)

data class TopicsUiState(
    val studentName: String = "",
    val isLoading: Boolean = true,
    val error: String? = null,
    val rows: List<TopicRow> = emptyList(),
    /** The class has RANDOM_DRAW topics, so the Random draw button is shown. */
    val canDraw: Boolean = false,
    val left: Boolean = false,
    val isDemo: Boolean = false,
)

class TopicsViewModel(private val repository: VivaRepository, private val session: StudentSession) : ViewModel() {
    private val mutableState = MutableStateFlow(
        TopicsUiState(studentName = session.student?.displayName.orEmpty(), isDemo = session.isDemo),
    )
    val state: StateFlow<TopicsUiState> = mutableState.asStateFlow()
    private var topics: List<TopicForStudent> = emptyList()

    /** Loads topics and scores. Called each time the screen is shown, so new scores appear. */
    fun load() {
        val student = session.student ?: return
        mutableState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                topics = repository.studentTopics(student.classId)
                val best = bestScores(repository.studentAttempts(student.id))
                mutableState.update { state ->
                    state.copy(
                        isLoading = false,
                        rows = choosableTopics(topics).map { TopicRow(it, best[it.id]) },
                        canDraw = topics.any { it.mode == TopicMode.RANDOM_DRAW },
                    )
                }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    /** Picks a RANDOM_DRAW topic for the student, or `null` when there is none. */
    fun draw(): TopicForStudent? = drawTopic(topics)

    fun onLeaveClass() {
        session.leaveClass()
        mutableState.update { it.copy(left = true) }
    }
}
