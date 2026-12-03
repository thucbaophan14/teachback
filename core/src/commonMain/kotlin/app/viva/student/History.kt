package app.viva.student

import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.FollowUpVerdict
import app.viva.model.TopicForStudent

/** One past attempt in the history list (SPEC 6.2). */
data class HistoryEntry(
    val attemptId: String,
    /** 1 for the student's first attempt at the topic. */
    val number: Int,
    val durationMs: Long,
    val status: AttemptStatus,
    /** `null` until the attempt is graded. */
    val scorePercent: Int?,
    val followUpVerdict: FollowUpVerdict?,
) {
    /** Only graded attempts have a result screen to open. */
    val canOpen: Boolean get() = status == AttemptStatus.DONE && scorePercent != null
}

data class TopicHistory(val topicId: String, val title: String, val entries: List<HistoryEntry>)

/** Title used for attempts whose topic is no longer published. */
const val UNKNOWN_TOPIC_TITLE = "Topic no longer available"

/**
 * Groups attempts by topic, in the order of [topics], with topics that are no longer published last.
 * Within a topic the newest attempt comes first; numbers count from the oldest.
 */
fun attemptHistory(attempts: List<Attempt>, topics: List<TopicForStudent>): List<TopicHistory> {
    val titles = topics.associate { it.id to it.title }
    val order = topics.withIndex().associate { (index, topic) -> topic.id to index }
    return attempts
        .groupBy { it.topicId }
        .map { (topicId, topicAttempts) ->
            val entries = topicAttempts
                .sortedBy { it.createdAt }
                .mapIndexed { index, attempt -> attempt.toEntry(number = index + 1) }
                .reversed()
            TopicHistory(topicId, titles[topicId] ?: UNKNOWN_TOPIC_TITLE, entries)
        }
        .sortedBy { order[it.topicId] ?: Int.MAX_VALUE }
}

private fun Attempt.toEntry(number: Int) = HistoryEntry(
    attemptId = id,
    number = number,
    durationMs = durationMs,
    status = status,
    scorePercent = review?.scorePercent?.takeIf { status == AttemptStatus.DONE },
    followUpVerdict = followUp?.answerVerdict,
)
