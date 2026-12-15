package app.viva.ui.teacher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.ClassReviewRepository
import app.viva.api.TeacherRepository
import app.viva.api.VivaApiException
import app.viva.data.TeacherSession
import app.viva.feedback.RatingCounts
import app.viva.feedback.feedbackCounts
import app.viva.model.AnalogyCheck
import app.viva.model.FeedbackEntry
import app.viva.model.FeedbackSubject
import app.viva.model.KeyPoint
import app.viva.model.MisconceptionStat
import app.viva.model.StudentRow
import app.viva.model.VerdictPair
import app.viva.teacher.AgreementStrength
import app.viva.teacher.counted
import app.viva.teacher.formatKappa
import app.viva.teacher.holdsUp
import app.viva.teacher.missed
import app.viva.teacher.mostMissed
import app.viva.teacher.percent
import app.viva.teacher.strength
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** "2/3 missed: the statement" (SPEC 2.3). */
data class MissedPoint(val number: Int, val statement: String, val missed: Int, val counted: Int)

/** How often the AI verdict matches the teacher's (SPEC 5.6), ready to show. */
data class AgreementView(
    val percent: Int,
    val agreed: Int,
    val checked: Int,
    /** Cohen's kappa with two decimals, `null` when undefined. */
    val kappa: String?,
    val strength: AgreementStrength?,
    /** The most frequent AI → teacher changes. */
    val disagreements: List<VerdictPair>,
)

/** One student's analogy; [row] opens the attempt. */
data class AnalogyItem(val row: StudentRow, val analogy: AnalogyCheck, val holdsUp: Boolean)

data class DashboardUiState(
    val title: String = "",
    val isLoading: Boolean = true,
    val error: String? = null,
    val keyPoints: List<KeyPoint> = emptyList(),
    val mostMissed: List<MissedPoint> = emptyList(),
    val misconceptions: List<MisconceptionStat> = emptyList(),
    val rows: List<StudentRow> = emptyList(),
    val averageScore: Int? = null,
    val attemptCount: Int = 0,
    /** `null` until the teacher has checked a point. */
    val agreement: AgreementView? = null,
    /** Analogies across the class, the ones that hold up first (SPEC 5.7). */
    val analogies: List<AnalogyItem> = emptyList(),
    /** Students' ratings of the grading and the tutor, one per student, attempt and subject. */
    val feedbackCounts: Map<FeedbackSubject, RatingCounts> = emptyMap(),
    /** The newest feedback, to read. */
    val feedback: List<FeedbackEntry> = emptyList(),
)

/**
 * Class results for one topic: most-missed points, misconceptions, the student matrix, the class's analogies
 * and the agreement between the AI and the teacher (SPEC 6.3).
 */
class DashboardViewModel(
    private val repository: TeacherRepository,
    private val review: ClassReviewRepository,
    private val session: TeacherSession,
    private val topicId: String,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DashboardUiState())
    val state: StateFlow<DashboardUiState> = mutableState.asStateFlow()

    /** Called each time the screen is shown, so overrides made in the attempt detail show up. */
    fun load() {
        val classroom = session.classroom ?: return
        mutableState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val topic = repository.teacherTopics(classroom.id).firstOrNull { it.id == topicId }
                    ?: throw VivaApiException("This topic no longer exists.")
                val summary = review.topicSummary(topicId)
                val feedback = loadFeedback()
                val numbers = topic.keyPoints.withIndex().associate { (index, point) ->
                    point.id to (index + 1 to point)
                }
                mutableState.update {
                    it.copy(
                        title = topic.title,
                        isLoading = false,
                        keyPoints = topic.keyPoints,
                        mostMissed = summary.mostMissed().mapNotNull { stat ->
                            numbers[stat.keyPointId]?.let { (number, point) ->
                                MissedPoint(number, point.statement, stat.missed, stat.counted)
                            }
                        },
                        misconceptions = summary.misconceptions,
                        rows = summary.matrix,
                        averageScore = summary.averageScore,
                        attemptCount = summary.attemptCount,
                        analogies = summary.analogies.mapNotNull { entry ->
                            summary.matrix.firstOrNull { it.attemptId == entry.attemptId }?.let { row ->
                                AnalogyItem(row, entry.analogy, entry.analogy.holdsUp)
                            }
                        },
                        feedbackCounts = feedbackCounts(feedback.map { entry -> entry.feedback }),
                        feedback = feedback.take(FEEDBACK_LIMIT),
                        agreement = summary.agreement?.let { agreement ->
                            AgreementView(
                                percent = agreement.percent,
                                agreed = agreement.agreed,
                                checked = agreement.checked,
                                kappa = agreement.kappa?.let(::formatKappa),
                                strength = agreement.strength,
                                disagreements = agreement.disagreements.take(DISAGREEMENT_LIMIT),
                            )
                        },
                    )
                }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    /** Best effort: the class results are still shown when feedback cannot be loaded. */
    private suspend fun loadFeedback(): List<FeedbackEntry> = try {
        review.topicFeedback(topicId)
    } catch (_: VivaApiException) {
        emptyList()
    }
}

private const val DISAGREEMENT_LIMIT = 3
private const val FEEDBACK_LIMIT = 20
