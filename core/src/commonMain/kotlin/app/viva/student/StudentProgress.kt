package app.viva.student

import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.TopicForStudent
import app.viva.model.TopicMode
import kotlin.random.Random

/** Best score per topic id, counting only graded attempts. */
fun bestScores(attempts: List<Attempt>): Map<String, Int> = attempts
    .filter { it.status == AttemptStatus.DONE && it.review != null }
    .groupBy { it.topicId }
    .mapValues { (_, graded) -> graded.maxOf { it.review?.scorePercent ?: 0 } }

/** Topics the student picks from the list. RANDOM_DRAW topics are only reached with [drawTopic]. */
fun choosableTopics(topics: List<TopicForStudent>): List<TopicForStudent> =
    topics.filter { it.mode == TopicMode.STUDENT_CHOOSES }

/** Picks one RANDOM_DRAW topic, or `null` when the class has none. */
fun drawTopic(topics: List<TopicForStudent>, random: Random = Random.Default): TopicForStudent? =
    topics.filter { it.mode == TopicMode.RANDOM_DRAW }.randomOrNull(random)
