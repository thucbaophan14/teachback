package app.viva.ui

import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.model.AskTutorRequest
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.HealthResponse
import app.viva.model.SendFeedbackRequest
import app.viva.model.Student
import app.viva.model.StudentFeedback
import app.viva.model.TopicForStudent
import app.viva.model.TutorReply
import app.viva.platform.AppDirs
import app.viva.platform.AudioPlayer
import app.viva.platform.AudioRecorder
import app.viva.platform.Recording
import app.viva.platform.TextSpeaker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random

/** In-memory repository; each call can be scripted per test. */
class FakeRepository : VivaRepository {
    var joinResult: Result<Student> = Result.success(Student("st1", "c1", "An"))
    var topics: List<TopicForStudent> = emptyList()
    var attempts: List<Attempt> = emptyList()
    val attemptStatuses = ArrayDeque<Attempt>()
    var uploadError: VivaApiException? = null
    val uploads = mutableListOf<ByteArray>()

    override suspend fun health() = HealthResponse("ok", "mock")

    override suspend fun joinClass(joinCode: String, displayName: String): Student = joinResult.getOrThrow()

    override suspend fun studentTopics(classId: String) = topics

    override suspend fun uploadAttempt(topicId: String, studentId: String, wav: ByteArray): Attempt {
        uploadError?.let { throw it }
        uploads += wav
        return attempt("a1", AttemptStatus.UPLOADED)
    }

    override suspend fun attempt(attemptId: String): Attempt = attemptStatuses.removeFirst()

    override suspend fun attemptAudio(attemptId: String) = ByteArray(0)

    override suspend fun studentAttempts(studentId: String) = attempts

    var followUpResult: Result<Attempt> = Result.failure(VivaApiException("No follow-up scripted."))
    val followUpUploads = mutableListOf<ByteArray>()

    /** What each live chunk "says", in order; empty text once the script runs out. */
    val liveTexts = ArrayDeque<String>()
    val liveChunks = mutableListOf<Long>()

    override suspend fun liveTranscript(topicId: String, wav: ByteArray, startMs: Long): String {
        liveChunks += startMs
        return liveTexts.removeFirstOrNull().orEmpty()
    }

    override suspend fun answerFollowUp(attemptId: String, wav: ByteArray): Attempt {
        followUpUploads += wav
        return followUpResult.getOrThrow()
    }

    var tutorResult: Result<TutorReply> = Result.success(TutorReply("An answer."))
    val tutorRequests = mutableListOf<AskTutorRequest>()

    override suspend fun askTutor(attemptId: String, request: AskTutorRequest): TutorReply {
        tutorRequests += request
        return tutorResult.getOrThrow()
    }

    var feedbackError: VivaApiException? = null
    val sentFeedback = mutableListOf<Pair<SendFeedbackRequest, ByteArray?>>()

    override suspend fun sendFeedback(
        attemptId: String,
        request: SendFeedbackRequest,
        voice: ByteArray?,
    ): StudentFeedback {
        feedbackError?.let { throw it }
        sentFeedback += request to voice
        return StudentFeedback(
            id = "f1",
            attemptId = attemptId,
            topicId = "t1",
            studentId = request.studentId,
            subject = request.subject,
            rating = request.rating,
            text = request.text,
            hasVoice = voice != null,
            createdAt = 0,
        )
    }
}

fun attempt(id: String, status: AttemptStatus, errorMessage: String? = null) = Attempt(
    id = id,
    topicId = "t1",
    studentId = "st1",
    durationMs = 30_000,
    status = status,
    errorMessage = errorMessage,
    createdAt = 0,
)

class TempAppDirs : AppDirs {
    override val cacheDir: String = Path(SystemTemporaryDirectory, "viva-test-${Random.nextLong()}").toString()
}

/** Records nothing; [stop] writes a tiny file at the path it was given. */
class FakeRecorder : AudioRecorder {
    var startError: IllegalStateException? = null

    /** A WAV file written when recording starts, as if the microphone had already captured it. */
    var audioOnStart: ByteArray? = null
    var started = false
    var cancelled = false
    private var path = ""

    override val levels: Flow<Float> = emptyFlow()

    override suspend fun start(outputPath: String) {
        startError?.let { throw it }
        path = outputPath
        started = true
        audioOnStart?.let { audio -> SystemFileSystem.sink(Path(path)).buffered().use { it.write(audio) } }
    }

    /** Writes a few bytes, so the view model has a file to upload. */
    override suspend fun stop(): Recording {
        SystemFileSystem.sink(Path(path)).buffered().use { it.write(byteArrayOf(1, 2, 3)) }
        return Recording(path, durationMs = 0)
    }

    override fun cancel() {
        cancelled = true
    }
}

/** Plays nothing. */
class SilentPlayer : AudioPlayer {
    override val positionMs = MutableStateFlow(0L)
    override val isPlaying = MutableStateFlow(false)
    override suspend fun load(path: String) = Unit
    override fun play(fromMs: Long, toMs: Long?) = Unit
    override fun stop() = Unit
}

/** Remembers what it was asked to read. */
class FakeSpeaker(override val isAvailable: Boolean = true) : TextSpeaker {
    override val isSpeaking = MutableStateFlow(false)
    val spoken = mutableListOf<String>()

    override fun speak(text: String) {
        spoken += text
        isSpeaking.value = true
    }

    override fun stop() {
        isSpeaking.value = false
    }
}
