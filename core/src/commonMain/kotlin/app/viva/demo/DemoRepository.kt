package app.viva.demo

import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.audio.AudioFormat
import app.viva.audio.WavInfo
import app.viva.model.AskTutorRequest
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.HealthResponse
import app.viva.model.SendFeedbackRequest
import app.viva.model.Student
import app.viva.model.StudentFeedback
import app.viva.model.TopicForStudent
import app.viva.model.Transcript
import app.viva.model.TutorReply
import app.viva.model.forStudent
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * [VivaRepository] that runs inside the app with bundled topics (SPEC 10). Recordings are kept in
 * memory and played back, but the result is the prepared one. Status moves through TRANSCRIBING
 * and GRADING like a real server, so the processing screen behaves the same.
 */
class DemoRepository(
    private val loadTopics: suspend () -> List<DemoTopic>,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val stepDuration: Duration = DEFAULT_STEP,
) : VivaRepository {
    private val lock = Mutex()
    private var topics: List<DemoTopic>? = null
    private val attempts = mutableListOf<StoredAttempt>()

    /** Makes attempt ids unique across app launches, so data kept on the device never matches an old attempt. */
    private val runId = Random.nextLong(RUN_ID_BOUND).toString(RUN_ID_RADIX)

    /** [isRetry] is true from the student's second try at a topic, which gets [DemoTopic.retryReview]. */
    private inner class StoredAttempt(
        val attempt: Attempt,
        val audio: ByteArray,
        val uploadedAt: TimeMark,
        val isRetry: Boolean,
    ) {
        val topicId: String get() = attempt.topicId
        var followUpAnswered = false

        /** The attempt as it looks now: one step per [stepDuration], then the prepared result. */
        fun progressed(demo: DemoTopic): Attempt {
            val elapsed = uploadedAt.elapsedNow()
            return when {
                elapsed < stepDuration -> attempt.copy(status = AttemptStatus.TRANSCRIBING)

                elapsed < stepDuration * 2 -> attempt.copy(status = AttemptStatus.GRADING, transcript = demo.transcript)

                else -> attempt.copy(
                    status = AttemptStatus.DONE,
                    transcript = demo.transcript,
                    review = if (isRetry) demo.retryReview() else demo.preparedReview(),
                    followUp = if (followUpAnswered) {
                        demo.followUp.answered(Transcript(emptyList()), demo.followUpAnswer)
                    } else {
                        demo.followUp
                    },
                )
            }
        }
    }

    override suspend fun health() = HealthResponse(status = "ok", aiMode = "demo")

    override suspend fun joinClass(joinCode: String, displayName: String): Student = DemoStudent

    override suspend fun studentTopics(classId: String): List<TopicForStudent> = topics().map { it.topic.forStudent() }

    override suspend fun uploadAttempt(topicId: String, studentId: String, wav: ByteArray): Attempt {
        topic(topicId)
        val info = WavInfo.parse(wav) ?: throw VivaApiException("This recording is not a WAV file.")
        if (info.durationMs < AudioFormat.MIN_DURATION_MS) {
            throw VivaApiException("The recording is too short. Explain for at least 20 seconds.")
        }
        return lock.withLock {
            val attempt = Attempt(
                id = "demo-attempt-$runId-${attempts.size + 1}",
                topicId = topicId,
                studentId = studentId,
                durationMs = info.durationMs,
                status = AttemptStatus.UPLOADED,
                createdAt = attempts.size.toLong(),
            )
            val isRetry = attempts.any { it.topicId == topicId && it.attempt.studentId == studentId }
            attempts += StoredAttempt(attempt, wav, timeSource.markNow(), isRetry)
            attempt
        }
    }

    /** The words of the prepared transcript that fall inside the chunk, as if the student had said them. */
    override suspend fun liveTranscript(topicId: String, wav: ByteArray, startMs: Long): String {
        val durationMs = WavInfo.parse(wav)?.durationMs ?: 0
        return topic(topicId).transcript.textBetween(startMs, startMs + durationMs)
    }

    override suspend fun attempt(attemptId: String): Attempt = stored(attemptId).let {
        it.progressed(topic(it.topicId))
    }

    override suspend fun attemptAudio(attemptId: String): ByteArray = stored(attemptId).audio

    override suspend fun studentAttempts(studentId: String): List<Attempt> = lock.withLock { attempts.toList() }
        .filter { it.attempt.studentId == studentId }
        .map { it.progressed(topic(it.topicId)) }

    override suspend fun answerFollowUp(attemptId: String, wav: ByteArray): Attempt {
        val stored = stored(attemptId)
        val demo = topic(stored.topicId)
        if (stored.progressed(demo).status != AttemptStatus.DONE) {
            throw VivaApiException("This attempt is still being checked.")
        }
        val info = WavInfo.parse(wav) ?: throw VivaApiException("This recording is not a WAV file.")
        if (info.durationMs < AudioFormat.MIN_DURATION_MS) {
            throw VivaApiException("The answer is too short. Speak for at least 20 seconds.")
        }
        lock.withLock { stored.followUpAnswered = true }
        return stored.progressed(demo)
    }

    /** The tutor needs a live server; demo mode says so instead of making up an answer. */
    override suspend fun askTutor(attemptId: String, request: AskTutorRequest): TutorReply {
        stored(attemptId)
        return TutorReply(DEMO_TUTOR_ANSWER)
    }

    /** Demo feedback is not kept: there is no teacher to read it. */
    override suspend fun sendFeedback(
        attemptId: String,
        request: SendFeedbackRequest,
        voice: ByteArray?,
    ): StudentFeedback {
        val stored = stored(attemptId)
        return StudentFeedback(
            id = "demo-feedback",
            attemptId = attemptId,
            topicId = stored.topicId,
            studentId = request.studentId,
            subject = request.subject,
            rating = request.rating,
            text = request.text,
            hasVoice = voice != null,
            createdAt = 0,
        )
    }

    private suspend fun stored(attemptId: String): StoredAttempt = lock.withLock {
        attempts.firstOrNull { it.attempt.id == attemptId }
    } ?: throw VivaApiException("Attempt not found.", statusCode = NOT_FOUND)

    private suspend fun topic(topicId: String): DemoTopic =
        topics().firstOrNull { it.topic.id == topicId } ?: throw VivaApiException("Topic not found.", NOT_FOUND)

    private suspend fun topics(): List<DemoTopic> = lock.withLock { topics ?: loadTopics().also { topics = it } }

    companion object {
        /** Same pace as the mock server (SPEC 8.5). */
        val DEFAULT_STEP = 1_500.milliseconds

        const val DEMO_TUTOR_ANSWER =
            "Demo mode: the AI tutor answers only when the app is connected to a server."
        private const val NOT_FOUND = 404
        private const val RUN_ID_BOUND = 1L shl 40
        private const val RUN_ID_RADIX = 36
    }
}
