package app.viva.ui.teacher

import app.viva.model.Language
import app.viva.model.TopicMode
import app.viva.teacher.nextKeyPointId
import app.viva.teacher.nextOutlineId

/** Every change the teacher can make in the topic editor. */
sealed interface TopicEdit {
    data class Title(val value: String) : TopicEdit

    data class SourceText(val value: String) : TopicEdit

    data class SetLanguage(val value: Language) : TopicEdit

    data class TimeLimit(val minutes: Int) : TopicEdit

    data class Mode(val value: TopicMode) : TopicEdit

    data class PointText(val index: Int, val statement: String) : TopicEdit

    data class PointMistakes(val index: Int, val mistakes: String) : TopicEdit

    data object AddPoint : TopicEdit

    data class DeletePoint(val index: Int) : TopicEdit

    /** Moves a point up (-1) or down (+1); the order is the order students see in feedback. */
    data class MovePoint(val index: Int, val direction: Int) : TopicEdit

    /** An edit to the outline students follow while recording. */
    sealed interface SectionEdit : TopicEdit

    data class SectionHeading(val index: Int, val heading: String) : SectionEdit

    data class SectionPrompts(val index: Int, val prompts: String) : SectionEdit

    data class SectionCues(val index: Int, val cues: String) : SectionEdit

    data object AddSection : SectionEdit

    data class DeleteSection(val index: Int) : SectionEdit

    /** Moves an outline section up (-1) or down (+1); students explain in this order. */
    data class MoveSection(val index: Int, val direction: Int) : SectionEdit
}

/** The editor state after one edit. Edits that make no sense (moving past the end) change nothing. */
fun TopicEditorUiState.applying(edit: TopicEdit): TopicEditorUiState = when (edit) {
    is TopicEdit.Title -> copy(title = edit.value)
    is TopicEdit.SourceText -> copy(sourceText = edit.value)
    is TopicEdit.SetLanguage -> copy(language = edit.value)
    is TopicEdit.TimeLimit -> copy(timeLimitMinutes = edit.minutes)
    is TopicEdit.Mode -> copy(mode = edit.value)
    is TopicEdit.PointText -> copy(points = points.changed(edit.index) { copy(statement = edit.statement) })
    is TopicEdit.PointMistakes -> copy(points = points.changed(edit.index) { copy(mistakes = edit.mistakes) })
    TopicEdit.AddPoint -> copy(points = points + EditablePoint(nextKeyPointId(points.map { it.toKeyPoint() }), ""))
    is TopicEdit.DeletePoint -> copy(points = points.filterIndexed { i, _ -> i != edit.index })
    is TopicEdit.MovePoint -> copy(points = points.moved(edit.index, edit.direction))
    is TopicEdit.SectionEdit -> copy(sections = sections.applying(edit))
}.copy(error = null)

private fun List<EditableSection>.applying(edit: TopicEdit.SectionEdit): List<EditableSection> = when (edit) {
    is TopicEdit.SectionHeading -> changed(edit.index) { copy(heading = edit.heading) }
    is TopicEdit.SectionPrompts -> changed(edit.index) { copy(prompts = edit.prompts) }
    is TopicEdit.SectionCues -> changed(edit.index) { copy(cues = edit.cues) }
    TopicEdit.AddSection -> this + EditableSection(nextOutlineId(map { it.toSection() }), "")
    is TopicEdit.DeleteSection -> filterIndexed { i, _ -> i != edit.index }
    is TopicEdit.MoveSection -> moved(edit.index, edit.direction)
}

private fun <T> List<T>.changed(index: Int, change: T.() -> T) = mapIndexed { i, item ->
    if (i ==
        index
    ) {
        item.change()
    } else {
        item
    }
}

private fun <T> List<T>.moved(index: Int, direction: Int): List<T> {
    val target = index + direction
    return if (index !in indices || target !in indices) this else toMutableList().apply { add(target, removeAt(index)) }
}
