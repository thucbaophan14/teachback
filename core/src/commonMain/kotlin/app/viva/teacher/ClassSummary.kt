package app.viva.teacher

import app.viva.grading.Score
import app.viva.model.AnalogyCheck
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.ClassAnalogy
import app.viva.model.MisconceptionStat
import app.viva.model.PointStat
import app.viva.model.Student
import app.viva.model.StudentRow
import app.viva.model.Topic
import app.viva.model.TopicSummary
import app.viva.model.Verdict
import kotlin.math.roundToInt

/**
 * Builds the class summary for a topic from the latest graded attempt of each student (SPEC 5.3).
 * Misconceptions come from analogies and from INCORRECT feedback; similar wordings are grouped and each
 * attempt counts once per group.
 * Agreement with the teacher counts every graded attempt, because the teacher may check older ones.
 */
fun buildSummary(topic: Topic, attempts: List<Attempt>, students: List<Student>): TopicSummary {
    val graded = attempts.filter { it.topicId == topic.id && it.status == AttemptStatus.DONE && it.review != null }
    val latest = graded.groupBy { it.studentId }.values.map { forStudent -> forStudent.maxBy { it.createdAt } }
    val names = students.associate { it.id to it.displayName }
    val verdictsByAttempt = latest.associateWith { attempt ->
        attempt.review?.pointResults.orEmpty().associate { it.keyPointId to it.effectiveVerdict }
    }
    return TopicSummary(
        topicId = topic.id,
        attemptCount = graded.size,
        pointStats = topic.keyPoints.map { point ->
            val verdicts = verdictsByAttempt.values.mapNotNull { it[point.id] }
            PointStat(
                keyPointId = point.id,
                covered = verdicts.count { it == Verdict.COVERED },
                partial = verdicts.count { it == Verdict.PARTIAL },
                missing = verdicts.count { it == Verdict.MISSING },
                incorrect = verdicts.count { it == Verdict.INCORRECT },
            )
        },
        misconceptions = misconceptions(latest),
        matrix = latest
            .map { attempt ->
                StudentRow(
                    studentId = attempt.studentId,
                    displayName = names[attempt.studentId] ?: UNKNOWN_STUDENT,
                    attemptId = attempt.id,
                    verdicts = verdictsByAttempt.getValue(attempt),
                )
            }
            .sortedBy { it.displayName.lowercase() },
        averageScore = latest.mapNotNull {
            it.review?.scorePercent
        }.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
        agreement = agreement(graded.flatMap { it.review?.pointResults.orEmpty() }),
        analogies = classAnalogies(latest, names),
    )
}

private fun misconceptions(attempts: List<Attempt>): List<MisconceptionStat> {
    val mentions = attempts.flatMap { attempt ->
        val review = attempt.review ?: return@flatMap emptyList()
        val fromAnalogies = review.analogies.mapNotNull { it.revealedMisconception?.trim() }
        val fromIncorrect = review.pointResults.filter {
            it.effectiveVerdict == Verdict.INCORRECT
        }.map { it.feedback.trim() }
        (fromAnalogies + fromIncorrect).filter { it.isNotEmpty() }.distinct().map { it to attempt.id }
    }
    return groupSimilarTexts(mentions)
        .map { group ->
            val attemptIds = group.items.distinct()
            MisconceptionStat(
                text = group.wordings.first(),
                count = attemptIds.size,
                exampleAttemptId = attemptIds.first(),
                otherWordings = group.wordings.drop(1),
            )
        }
        .sortedByDescending { it.count }
}

/** The analogies of [attempts]: the ones that hold up first, then by student name. */
private fun classAnalogies(attempts: List<Attempt>, names: Map<String, String>): List<ClassAnalogy> = attempts
    .flatMap { attempt ->
        val name = names[attempt.studentId] ?: UNKNOWN_STUDENT
        attempt.review?.analogies.orEmpty().map { ClassAnalogy(attempt.id, attempt.studentId, name, it) }
    }
    .sortedWith(compareByDescending<ClassAnalogy> { it.analogy.holdsUp }.thenBy { it.displayName.lowercase() })

/**
 * An analogy holds up for the topic when every mapping is correct and it reveals no misconception.
 * A break that does not matter for this topic is fine: every analogy stops matching somewhere.
 */
val AnalogyCheck.holdsUp: Boolean
    get() = mappings.all { it.correct } && !breakMatters && revealedMisconception.isNullOrBlank()

/** Students who missed the point or got it wrong. */
val PointStat.missed: Int get() = missing + incorrect

/** Students counted for this point (NEEDS_REVIEW is not counted, like in the score). */
val PointStat.counted: Int get() = covered + partial + missing + incorrect

/** The key points most students missed or got wrong, worst first; points nobody missed are left out. */
fun TopicSummary.mostMissed(limit: Int = MOST_MISSED_LIMIT): List<PointStat> =
    pointStats.filter { it.missed > 0 }.sortedByDescending { it.missed }.take(limit)

/** Share of credit in the class for one point, 0..1, by the score rules (SPEC 5.1). */
fun PointStat.creditShare(): Double? = if (counted == 0) {
    null
} else {
    (covered * (Score.credit(Verdict.COVERED) ?: 0.0) + partial * (Score.credit(Verdict.PARTIAL) ?: 0.0)) / counted
}

const val MOST_MISSED_LIMIT = 3
private const val UNKNOWN_STUDENT = "Unknown student"
