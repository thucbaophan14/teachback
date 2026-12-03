package app.viva.ui.teacher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.TeacherRepository
import app.viva.api.VivaApiException
import app.viva.data.TeacherSession
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.OutlineSection
import app.viva.model.Topic
import app.viva.model.TopicMode
import app.viva.model.TopicStatus
import app.viva.teacher.KeyPointLint
import app.viva.teacher.OutlineLint
import app.viva.teacher.cleanedOutline
import app.viva.teacher.joinOutlineList
import app.viva.teacher.splitOutlineList
import app.viva.teacher.withUniqueIds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** An outline section as the teacher edits it; prompts and cue words are each one line separated by `;`. */
data class EditableSection(val id: String, val heading: String, val prompts: String = "", val cues: String = "") {
    fun toSection() = OutlineSection(id, heading, prompts = splitOutlineList(prompts), cues = splitOutlineList(cues))

    companion object {
        fun from(section: OutlineSection) = EditableSection(
            section.id,
            section.heading,
            joinOutlineList(section.prompts),
            joinOutlineList(section.cues),
        )
    }
}

/** A key point as the teacher edits it; common mistakes are one line separated by semicolons. */
data class EditablePoint(val id: String, val statement: String, val mistakes: String = "") {
    val warnings: List<String> get() = KeyPointLint.pointWarnings(statement)

    fun toKeyPoint() = KeyPoint(id = id, statement = statement, commonMistakes = mistakes.split(MISTAKE_SEPARATOR))

    companion object {
        const val MISTAKE_SEPARATOR = ";"

        fun from(point: KeyPoint) =
            EditablePoint(point.id, point.statement, point.commonMistakes.joinToString("$MISTAKE_SEPARATOR "))
    }
}

data class TopicEditorUiState(
    val topicId: String? = null,
    val title: String = "",
    val language: Language = Language.EN,
    val sourceText: String = "",
    val points: List<EditablePoint> = emptyList(),
    /** The parts students follow while recording, in order. */
    val sections: List<EditableSection> = emptyList(),
    val timeLimitMinutes: Int = DEFAULT_MINUTES,
    val mode: TopicMode = TopicMode.STUDENT_CHOOSES,
    val status: TopicStatus = TopicStatus.DRAFT,
    val isLoading: Boolean = false,
    val isExtracting: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    /** Set after saving; the screen goes back to the topic list. */
    val done: Boolean = false,
) {
    val topicWarnings: List<String> get() = KeyPointLint.topicWarnings(points.map { it.toKeyPoint() })

    /** Warnings per outline section, in the same order as [sections]. */
    val sectionWarnings: List<List<String>>
        get() {
            val keyPoints = points.map { it.toKeyPoint() }
            return sections.map { OutlineLint.sectionWarnings(it.toSection(), keyPoints) }
        }
    val canExtract: Boolean get() = sourceText.isNotBlank() && !isExtracting
    val canSave: Boolean get() = title.isNotBlank() && !isSaving

    companion object {
        const val DEFAULT_MINUTES = 4
        val MinuteChoices = listOf(2, 3, 4, 5)
    }
}

/**
 * Writes a topic (SPEC 2.1): title, language, notes, AI-suggested key points the teacher edits,
 * time limit and mode. New topics are saved as drafts; Publish makes them visible to students.
 */
class TopicEditorViewModel(
    private val repository: TeacherRepository,
    private val session: TeacherSession,
    topicId: String?,
) : ViewModel() {
    private val mutableState = MutableStateFlow(TopicEditorUiState(topicId = topicId, isLoading = topicId != null))
    val state: StateFlow<TopicEditorUiState> = mutableState.asStateFlow()

    init {
        if (topicId != null) load(topicId)
    }

    fun onEdit(edit: TopicEdit) = mutableState.update { it.applying(edit) }

    /** Asks the AI for key points from the notes. They replace the current list. */
    fun onExtract() {
        val current = state.value
        if (!current.canExtract) return
        mutableState.update { it.copy(isExtracting = true, error = null) }
        viewModelScope.launch {
            try {
                val points = repository.extractKeyPoints(current.sourceText, current.language)
                mutableState.update { it.copy(isExtracting = false, points = points.map(EditablePoint::from)) }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isExtracting = false, error = e.message) }
            }
        }
    }

    /** Saves the topic; with [publish] it also becomes visible to students. */
    fun onSave(publish: Boolean) {
        val current = state.value
        val classroom = session.classroom ?: return
        if (!current.canSave) return
        mutableState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                val topic = current.toTopic(classroom.id)
                val saved = if (current.topicId ==
                    null
                ) {
                    repository.createTopic(topic)
                } else {
                    repository.updateTopic(topic)
                }
                if (publish) repository.publishTopic(saved.id)
                mutableState.update { it.copy(isSaving = false, done = true) }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isSaving = false, error = e.message) }
            }
        }
    }

    private fun load(topicId: String) {
        val classroom = session.classroom ?: return
        viewModelScope.launch {
            try {
                val topic = repository.teacherTopics(classroom.id).firstOrNull { it.id == topicId }
                    ?: throw VivaApiException("This topic no longer exists.")
                mutableState.update { it.fromTopic(topic) }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }
}

private const val SECONDS_PER_MINUTE = 60

/** The warning comes one minute before the end (SPEC 2.1: 240 s with a warning at 180 s). */
private fun TopicEditorUiState.toTopic(classId: String) = Topic(
    id = topicId.orEmpty(),
    classId = classId,
    title = title.trim(),
    language = language,
    sourceText = sourceText,
    keyPoints = points.map { it.toKeyPoint() }.withUniqueIds(),
    outline = sections.map { it.toSection() }.cleanedOutline(),
    timeLimitSec = timeLimitMinutes * SECONDS_PER_MINUTE,
    warnAtSec = (timeLimitMinutes - 1) * SECONDS_PER_MINUTE,
    mode = mode,
    status = status,
)

private fun TopicEditorUiState.fromTopic(topic: Topic) = copy(
    title = topic.title,
    language = topic.language,
    sourceText = topic.sourceText,
    points = topic.keyPoints.map(EditablePoint::from),
    sections = topic.outline.map(EditableSection::from),
    timeLimitMinutes = topic.timeLimitSec / SECONDS_PER_MINUTE,
    mode = topic.mode,
    status = topic.status,
    isLoading = false,
)
