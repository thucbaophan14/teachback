package app.viva.server.pipeline

import app.viva.grading.EvidenceValidator
import app.viva.grading.alignedTo
import app.viva.grading.followUpTarget
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.Language
import app.viva.server.ai.AiProviderException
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
        val rawReview = ai.grader.grade(topic, transcript).alignedTo(topic.keyPoints, uncheckedFeedback(topic.language))
        val review = EvidenceValidator.validate(rawReview, transcript)
        val followUp = try {
            ai.grader.followUpQuestion(topic, review)
        } catch (e: AiProviderException) {
            // The result is useful without a follow-up question, so this failure is not fatal.
            log.warn("No follow-up question for attempt $attemptId", e)
            null
        }

        repos.attempts.update(attemptId) {
            it.copy(status = AttemptStatus.DONE, review = review, followUp = followUp)
        }
    }

    /**
     * Transcribes and grades the follow-up answer saved for [attemptId], synchronously (SPEC 7).
     * Throws [AiProviderException] when a provider fails; the attempt is then left unchanged.
     */
    suspend fun gradeFollowUp(attemptId: String): Attempt {
        val attempt = checkNotNull(repos.attempts.byId(attemptId)) { "Unknown attempt $attemptId" }
        val topic = checkNotNull(repos.topics.byId(attempt.topicId)) { "Unknown topic ${attempt.topicId}" }
        val followUp = checkNotNull(attempt.followUp) { "Attempt $attemptId has no follow-up question" }
        val review = checkNotNull(attempt.review) { "Attempt $attemptId has no review" }

        val answer = ai.transcriber.transcribe(repos.attempts.followUpAudioFile(attemptId), topic.language)
        val grade = ai.grader.gradeFollowUp(topic, followUp.question, followUpTarget(followUp, topic, review), answer)
        return checkNotNull(repos.attempts.update(attemptId) { it.copy(followUp = followUp.answered(answer, grade)) })
    }

    /** Feedback for a key point the model did not check; it becomes NEEDS_REVIEW. */
    private fun uncheckedFeedback(language: Language): String = when (language) {
        Language.EN -> "This point was not checked automatically. Your teacher will review it."
        Language.VI -> "Ý này chưa được chấm tự động. Giáo viên sẽ xem lại."
    }

    companion object {
        const val WORKERS = 2
        const val USER_ERROR_MESSAGE = "We could not check this recording. Please try again in a minute."
    }
}
