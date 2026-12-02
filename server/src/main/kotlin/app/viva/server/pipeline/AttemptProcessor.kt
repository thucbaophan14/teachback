package app.viva.server.pipeline

import app.viva.grading.EvidenceValidator
import app.viva.model.AttemptStatus
import app.viva.server.ai.AiServices
import app.viva.server.storage.Repositories
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * Processes uploaded attempts in the background (SPEC 3.3): a [Channel] of attempt ids read by
 * [WORKERS] coroutines. Every failure ends in status FAILED with a message the student can read.
 */
class AttemptProcessor(private val repos: Repositories, private val ai: AiServices, scope: CoroutineScope) {
    private val queue = Channel<String>(Channel.UNLIMITED)
    private val log = LoggerFactory.getLogger(AttemptProcessor::class.java)

    init {
        repeat(WORKERS) {
            scope.launch {
                for (attemptId in queue) process(attemptId)
            }
        }
    }

    fun submit(attemptId: String) {
        queue.trySend(attemptId)
    }

    @Suppress("TooGenericExceptionCaught") // Any failure must end as FAILED instead of a stuck attempt.
    private suspend fun process(attemptId: String) {
        try {
            runPipeline(attemptId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error("Attempt $attemptId failed", e)
            repos.attempts.update(attemptId) {
                it.copy(status = AttemptStatus.FAILED, errorMessage = USER_ERROR_MESSAGE)
            }
        }
    }

    private suspend fun runPipeline(attemptId: String) {
        val attempt = checkNotNull(repos.attempts.byId(attemptId)) { "Unknown attempt $attemptId" }
        val topic = checkNotNull(repos.topics.byId(attempt.topicId)) { "Unknown topic ${attempt.topicId}" }

        repos.attempts.update(attemptId) { it.copy(status = AttemptStatus.TRANSCRIBING) }
        val transcript = ai.transcriber.transcribe(repos.attempts.audioFile(attemptId), topic.language)

        repos.attempts.update(attemptId) { it.copy(status = AttemptStatus.GRADING, transcript = transcript) }
        val review = EvidenceValidator.validate(ai.grader.grade(topic, transcript), transcript)
        val followUp = ai.grader.followUpQuestion(topic, review)

        repos.attempts.update(attemptId) {
            it.copy(status = AttemptStatus.DONE, review = review, followUp = followUp)
        }
    }

    companion object {
        const val WORKERS = 2
        const val USER_ERROR_MESSAGE = "We could not check this recording. Please try again in a minute."
    }
}
