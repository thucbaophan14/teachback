package app.viva.model

import kotlinx.serialization.Serializable

// Request and response bodies of the REST API (SPEC 7) that are not domain models.

@Serializable
data class CreateClassRequest(val name: String)

/** Response of `POST /classes`. The token identifies the teacher on teacher routes (SPEC 9). */
@Serializable
data class CreatedClassroom(val classroom: Classroom, val teacherToken: String)

@Serializable
data class JoinClassRequest(val joinCode: String, val displayName: String)

/** Teacher override of one key point (SPEC 7). A `null` verdict removes the override. */
@Serializable
data class OverrideRequest(val verdict: Verdict?, val note: String? = null)

@Serializable
data class ExtractKeyPointsRequest(val sourceText: String, val language: Language)

/** Response of `POST /topics/{id}/live-transcript`: what was said in one chunk of a recording in progress. */
@Serializable
data class LiveTranscript(val text: String)

@Serializable
data class HealthResponse(val status: String, val aiMode: String)

@Serializable
data class ErrorResponse(val message: String)

object ApiPaths {
    const val PREFIX = "/api/v1"
    const val TEACHER_TOKEN_HEADER = "X-Teacher-Token"
    const val PART_TOPIC_ID = "topicId"
    const val PART_STUDENT_ID = "studentId"
    const val PART_AUDIO = "audio"
    const val PART_START_MS = "startMs"
    const val PART_FEEDBACK = "feedback"
}
