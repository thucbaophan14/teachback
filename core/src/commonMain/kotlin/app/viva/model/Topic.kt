package app.viva.model

import kotlinx.serialization.Serializable

@Serializable
enum class Language { EN, VI }

@Serializable
enum class TopicMode { STUDENT_CHOOSES, RANDOM_DRAW }

@Serializable
enum class TopicStatus { DRAFT, PUBLISHED }

@Serializable
data class KeyPoint(
    val id: String,
    /** One checkable claim. */
    val statement: String,
    /** At most two. */
    val commonMistakes: List<String> = emptyList(),
)

@Serializable
data class Topic(
    val id: String,
    val classId: String,
    val title: String,
    val language: Language,
    val sourceText: String,
    val keyPoints: List<KeyPoint>,
    val timeLimitSec: Int = DEFAULT_TIME_LIMIT_SEC,
    val warnAtSec: Int = DEFAULT_WARN_AT_SEC,
    val mode: TopicMode = TopicMode.STUDENT_CHOOSES,
    val status: TopicStatus = TopicStatus.DRAFT,
) {
    companion object {
        const val DEFAULT_TIME_LIMIT_SEC = 240
        const val DEFAULT_WARN_AT_SEC = 180
    }
}

/** What a student is allowed to see of a topic: no key points, no source text (SPEC 9). */
@Serializable
data class TopicForStudent(
    val id: String,
    val title: String,
    val language: Language,
    val timeLimitSec: Int,
    val warnAtSec: Int,
    val mode: TopicMode,
)

fun Topic.forStudent(): TopicForStudent = TopicForStudent(
    id = id,
    title = title,
    language = language,
    timeLimitSec = timeLimitSec,
    warnAtSec = warnAtSec,
    mode = mode,
)
