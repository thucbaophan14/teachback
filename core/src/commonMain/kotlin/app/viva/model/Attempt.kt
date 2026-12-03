package app.viva.model

import kotlinx.serialization.Serializable

@Serializable
enum class AttemptStatus {
    UPLOADED,
    TRANSCRIBING,
    GRADING,
    DONE,
    FAILED,
    ;

    val isFinished: Boolean get() = this == DONE || this == FAILED
}

@Serializable
data class Attempt(
    val id: String,
    val topicId: String,
    val studentId: String,
    val durationMs: Long,
    val status: AttemptStatus,
    val errorMessage: String? = null,
    val transcript: Transcript? = null,
    val review: Review? = null,
    val followUp: FollowUp? = null,
    val createdAt: Long,
)

@Serializable
data class PointStat(val keyPointId: String, val covered: Int, val partial: Int, val missing: Int, val incorrect: Int)

@Serializable
data class MisconceptionStat(
    /** The wording used most often. */
    val text: String,
    /** Attempts that show it. */
    val count: Int,
    val exampleAttemptId: String,
    /** Other wordings of the same misconception, grouped with [text] (SPEC 5.3). */
    val otherWordings: List<String> = emptyList(),
)

@Serializable
data class StudentRow(
    val studentId: String,
    val displayName: String,
    val attemptId: String,
    val verdicts: Map<String, Verdict>,
)

@Serializable
data class TopicSummary(
    val topicId: String,
    val attemptCount: Int,
    val pointStats: List<PointStat>,
    val misconceptions: List<MisconceptionStat>,
    /** One row per student, latest attempt. */
    val matrix: List<StudentRow>,
    /** Average score of the latest attempts, `null` before anyone was graded. */
    val averageScore: Int? = null,
    /** How often the AI verdict matches the teacher's, `null` until the teacher has checked a point. */
    val agreement: Agreement? = null,
    /** Every analogy of the latest attempts, the ones that hold up first (SPEC 5.7). */
    val analogies: List<ClassAnalogy> = emptyList(),
)

/** One student's analogy, for the teacher's list of analogies across the class. */
@Serializable
data class ClassAnalogy(
    val attemptId: String,
    val studentId: String,
    val displayName: String,
    val analogy: AnalogyCheck,
)

/** How many checked points the AI gave [ai] and the teacher gave [teacher]. */
@Serializable
data class VerdictPair(val ai: Verdict, val teacher: Verdict, val count: Int)

/**
 * Agreement between the AI and the teacher on the key points the teacher checked (SPEC 5.6).
 * [kappa] is Cohen's kappa, `null` when it is undefined (both sides used one verdict only).
 */
@Serializable
data class Agreement(
    val checked: Int,
    val agreed: Int,
    val kappa: Double?,
    /** The AI → teacher changes, most frequent first. */
    val disagreements: List<VerdictPair>,
)
