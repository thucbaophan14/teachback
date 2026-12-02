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
data class MisconceptionStat(val text: String, val count: Int, val exampleAttemptId: String)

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
)
