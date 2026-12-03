package app.viva.model

import kotlinx.serialization.Serializable

@Serializable
enum class Verdict { COVERED, PARTIAL, MISSING, INCORRECT, NEEDS_REVIEW }

@Serializable
data class Evidence(val segmentId: String, val quote: String, val startMs: Long = 0)

@Serializable
data class PointResult(
    val keyPointId: String,
    val verdict: Verdict,
    val evidence: List<Evidence>,
    /** 1–2 sentences, addressed to the student. */
    val feedback: String,
    /** Set by evidence validation (SPEC 5.2). */
    val evidenceRejected: Boolean = false,
    val teacherOverride: Verdict? = null,
    val teacherNote: String? = null,
) {
    /** The verdict that counts: the teacher's override when there is one, else the AI verdict. */
    val effectiveVerdict: Verdict get() = teacherOverride ?: verdict
}

@Serializable
data class Mapping(
    /** "water pressure" */
    val analogyElement: String,
    /** "voltage" */
    val conceptElement: String,
    val correct: Boolean,
    val note: String? = null,
)

@Serializable
data class AnalogyCheck(
    val quote: String,
    val segmentId: String,
    val startMs: Long = 0,
    val mappings: List<Mapping>,
    /** Where the analogy stops matching the concept. */
    val breaksDownAt: String?,
    /** Whether the break matters for this topic. */
    val breakMatters: Boolean,
    val revealedMisconception: String?,
)

@Serializable
data class Review(
    val pointResults: List<PointResult>,
    val analogies: List<AnalogyCheck>,
    /** 1–2 sentences. */
    val summary: String,
    /** Computed by shared code (SPEC 5.1), never by the AI. */
    val scorePercent: Int = 0,
)

@Serializable
enum class FollowUpVerdict { RESOLVED, PARTLY_RESOLVED, NOT_RESOLVED }

@Serializable
data class FollowUp(
    val question: String,
    val targetKeyPointId: String?,
    val targetAnalogyIndex: Int?,
    val answerTranscript: Transcript? = null,
    val answerVerdict: FollowUpVerdict? = null,
    val answerFeedback: String? = null,
) {
    val isAnswered: Boolean get() = answerVerdict != null

    /** This follow-up with the student's answer and its grade filled in. */
    fun answered(transcript: Transcript, grade: FollowUpGrade): FollowUp =
        copy(answerTranscript = transcript, answerVerdict = grade.verdict, answerFeedback = grade.feedback)
}

/** How well a follow-up answer fixed the weakness it targets (SPEC 8.4). */
@Serializable
data class FollowUpGrade(
    val verdict: FollowUpVerdict,
    /** 1–2 sentences, addressed to the student. */
    val feedback: String,
)
