package app.viva.ui.record

import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.data.LiveChunk
import app.viva.data.LiveChunkReader
import app.viva.data.RecordingFiles
import app.viva.data.StudentSession
import app.viva.model.OutlineSection
import app.viva.student.OutlineProgress
import app.viva.student.OutlineTracker
import app.viva.ui.common.toUserMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.io.IOException

/** The outline of the topic being explained, and live transcription to follow the student through it. */
interface OutlineSource {
    suspend fun outline(): List<OutlineSection>

    /** What the student said in a WAV chunk that starts [startMs] into the recording. */
    suspend fun transcribe(wav: ByteArray, startMs: Long): String
}

/** Reads the outline from the class topic list and transcribes chunks through [repository]. */
class TopicOutlineSource(
    private val topicId: String,
    private val repository: VivaRepository,
    private val session: StudentSession,
) : OutlineSource {
    override suspend fun outline(): List<OutlineSection> {
        val classId = session.student?.classId ?: return emptyList()
        return repository.studentTopics(classId).firstOrNull { it.id == topicId }?.outline.orEmpty()
    }

    override suspend fun transcribe(wav: ByteArray, startMs: Long): String =
        repository.liveTranscript(topicId, wav, startMs)
}

data class OutlineUiState(
    /** The parts to explain, in order. Empty when the topic has none. */
    val sections: List<OutlineSection> = emptyList(),
    val progress: OutlineProgress = OutlineProgress.start(emptyList()),
    /** Why the cursor is not following the student right now. Tapping a part still moves it. */
    val notice: String? = null,
)

/**
 * Shows the topic outline on the recording screen and moves its cursor to the part the student is
 * talking about. Every second it checks for new audio; once a few seconds have been recorded, that
 * chunk is transcribed and [OutlineTracker] decides where the student is. One chunk at a time, so a
 * slow answer delays the next chunk instead of piling up requests. Silent chunks are not sent, and after
 * [MAX_FAILURES] failed chunks in a row it stops asking, so an outage does not turn into a stream of
 * failed calls. This is only a guide: the full recording is still transcribed and graded as one piece.
 */
class OutlineFollower(private val source: OutlineSource, private val files: RecordingFiles) {
    private val mutableState = MutableStateFlow(OutlineUiState())
    val state: StateFlow<OutlineUiState> = mutableState.asStateFlow()
    private var failuresInARow = 0

    suspend fun load() {
        try {
            val outline = source.outline()
            mutableState.value = OutlineUiState(sections = outline, progress = OutlineProgress.start(outline))
        } catch (e: VivaApiException) {
            mutableState.update { it.copy(notice = "The outline could not be loaded. ${e.toUserMessage()}") }
        }
    }

    /** The student tapped a part: the cursor moves there. */
    fun jumpTo(index: Int) {
        mutableState.update { it.copy(progress = OutlineTracker.jumpTo(it.sections, it.progress, index)) }
    }

    /** Follows the recording written to [path] until the calling coroutine is cancelled. */
    suspend fun follow(path: String) {
        val reader = LiveChunkReader(files, path)
        failuresInARow = 0
        while (failuresInARow < MAX_FAILURES) {
            delay(CHECK_INTERVAL_MS)
            val chunk = if (state.value.sections.isEmpty()) null else reader.next()
            if (chunk != null && !chunk.silent) hear(chunk)
        }
        mutableState.update { it.copy(notice = "Stopped following. Tap a part to move the cursor.") }
    }

    private suspend fun hear(chunk: LiveChunk) {
        try {
            val text = source.transcribe(chunk.wav, chunk.startMs)
            failuresInARow = 0
            mutableState.update {
                it.copy(progress = OutlineTracker.heard(it.sections, it.progress, text), notice = null)
            }
        } catch (e: VivaApiException) {
            paused(e)
        } catch (e: IOException) {
            paused(e)
        }
    }

    private fun paused(error: Exception) {
        failuresInARow++
        mutableState.update { it.copy(notice = "Not following right now. ${error.toUserMessage()}") }
    }

    companion object {
        /** Failed chunks in a row after which live following stops for the rest of the recording. */
        const val MAX_FAILURES = 3

        private const val CHECK_INTERVAL_MS = 1_000L
    }
}
