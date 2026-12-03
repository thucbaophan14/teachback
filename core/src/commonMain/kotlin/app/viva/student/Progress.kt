package app.viva.student

import app.viva.grading.Score
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.Review

/** How one key point changed since the student's previous attempt at the topic. */
enum class PointChange { BETTER, WORSE, STILL_TO_FIX, KEPT }

/** [number] is the point's position in the topic, like on the result cards. */
data class PointProgress(val number: Int, val keyPointId: String, val change: PointChange)

/** The student's result compared with their previous attempt at the same topic (SPEC 5.8). */
data class AttemptProgress(val previousScore: Int, val currentScore: Int, val points: List<PointProgress>) {
    val better: List<Int> get() = numbers(PointChange.BETTER)
    val worse: List<Int> get() = numbers(PointChange.WORSE)
    val stillToFix: List<Int> get() = numbers(PointChange.STILL_TO_FIX)

    fun changeOf(keyPointId: String): PointChange? = points.firstOrNull { it.keyPointId == keyPointId }?.change

    private fun numbers(change: PointChange) = points.filter { it.change == change }.map { it.number }
}

/**
 * The student's latest graded attempt at the same topic before [current], or `null` for a first attempt.
 */
fun previousAttempt(current: Attempt, attempts: List<Attempt>): Attempt? = attempts
    .filter {
        it.id != current.id &&
            it.topicId == current.topicId &&
            it.studentId == current.studentId &&
            it.status == AttemptStatus.DONE &&
            it.review != null &&
            it.createdAt < current.createdAt
    }
    .maxByOrNull { it.createdAt }

/**
 * Compares two reviews point by point, by the credit each verdict earns (SPEC 5.1). Points that are not in
 * [previous], or that wait for the teacher in either review, are left out.
 */
fun progressSince(previous: Review, current: Review): AttemptProgress {
    val before = previous.pointResults.associate { it.keyPointId to Score.credit(it.effectiveVerdict) }
    val points = current.pointResults.mapIndexedNotNull { index, result ->
        val now = Score.credit(result.effectiveVerdict) ?: return@mapIndexedNotNull null
        val then = before[result.keyPointId] ?: return@mapIndexedNotNull null
        val change = when {
            now > then -> PointChange.BETTER
            now < then -> PointChange.WORSE
            now >= FULL_CREDIT -> PointChange.KEPT
            else -> PointChange.STILL_TO_FIX
        }
        PointProgress(index + 1, result.keyPointId, change)
    }
    return AttemptProgress(previous.scorePercent, current.scorePercent, points)
}

/** "point 2", "points 2 and 4", "points 1, 2 and 4". */
fun pointList(numbers: List<Int>): String = when (numbers.size) {
    0 -> ""
    1 -> "point ${numbers.single()}"
    else -> "points ${numbers.dropLast(1).joinToString(", ")} and ${numbers.last()}"
}

private const val FULL_CREDIT = 1.0
