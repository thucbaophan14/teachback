package app.viva.ui.record

import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.data.RecordingFiles
import app.viva.data.StudentSession
import app.viva.platform.Recording

/** Where a finished recording goes. Returns the id of the attempt it belongs to. */
fun interface RecordingSender {
    suspend fun send(recording: Recording): String
}

/** Uploads an explanation as a new attempt and keeps the file for playback on the result screen. */
class ExplanationSender(
    private val topicId: String,
    private val repository: VivaRepository,
    private val session: StudentSession,
    private val files: RecordingFiles,
) : RecordingSender {
    override suspend fun send(recording: Recording): String {
        val studentId = session.student?.id ?: throw VivaApiException("Join a class before recording.")
        val attempt = repository.uploadAttempt(topicId, studentId, files.read(recording.path))
        files.move(recording.path, files.attemptAudioPath(attempt.id))
        return attempt.id
    }
}

/** Sends a spoken answer to the follow-up question of [attemptId] (SPEC 6.2). */
class FollowUpSender(
    private val attemptId: String,
    private val repository: VivaRepository,
    private val files: RecordingFiles,
) : RecordingSender {
    override suspend fun send(recording: Recording): String {
        repository.answerFollowUp(attemptId, files.read(recording.path))
        files.move(recording.path, files.followUpAudioPath(attemptId))
        return attemptId
    }
}
