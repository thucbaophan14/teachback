package app.viva.ui.teacher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.ClassReviewRepository
import app.viva.api.TeacherRepository
import app.viva.api.VivaApiException
import app.viva.data.TeacherSession
import app.viva.model.Topic
import app.viva.model.TopicStatus
import app.viva.model.TopicSummary
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One topic in the teacher's list, with class results once it is published. */
data class TeacherTopicRow(val topic: Topic, val attemptCount: Int?, val averageScore: Int?)

data class TeacherTopicsUiState(
    val className: String = "",
    val joinCode: String = "",
    val teacherKey: String = "",
    val isLoading: Boolean = true,
    val error: String? = null,
    val rows: List<TeacherTopicRow> = emptyList(),
    val closed: Boolean = false,
)

/** The teacher's topics with status, attempt count and average score (SPEC 6.3). */
class TeacherTopicsViewModel(
    private val repository: TeacherRepository,
    private val review: ClassReviewRepository,
    private val session: TeacherSession,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        TeacherTopicsUiState(
            className = session.classroom?.name.orEmpty(),
            joinCode = session.classroom?.joinCode.orEmpty(),
            teacherKey = session.token.orEmpty(),
        ),
    )
    val state: StateFlow<TeacherTopicsUiState> = mutableState.asStateFlow()

    /** Called each time the screen is shown, so new topics and results appear. */
    fun load() {
        val classroom = session.classroom ?: return
        mutableState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val topics = repository.teacherTopics(classroom.id)
                val summaries = topics.filter { it.status == TopicStatus.PUBLISHED }
                    .map { async { review.topicSummary(it.id) } }
                    .awaitAll()
                    .associateBy(TopicSummary::topicId)
                mutableState.update { state ->
                    state.copy(
                        isLoading = false,
                        rows = topics.map { topic ->
                            val summary = summaries[topic.id]
                            TeacherTopicRow(topic, summary?.attemptCount, summary?.averageScore)
                        },
                    )
                }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun onCloseClass() {
        session.close()
        mutableState.update { it.copy(closed = true) }
    }
}
