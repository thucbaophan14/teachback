package app.viva.ui.teacher

import app.viva.model.Language
import app.viva.model.TopicMode
import app.viva.teacher.nextKeyPointId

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
}.copy(error = null)

private fun List<EditablePoint>.changed(index: Int, change: EditablePoint.() -> EditablePoint) =
    mapIndexed { i, point -> if (i == index) point.change() else point }

private fun List<EditablePoint>.moved(index: Int, direction: Int): List<EditablePoint> {
    val target = index + direction
    return if (index !in indices || target !in indices) this else toMutableList().apply { add(target, removeAt(index)) }
}
