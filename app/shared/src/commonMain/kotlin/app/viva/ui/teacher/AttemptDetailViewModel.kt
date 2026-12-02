package app.viva.ui.teacher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.ClassReviewRepository
import app.viva.api.TeacherRepository
import app.viva.api.VivaApiException
import app.viva.data.RecordingFiles
import app.viva.data.TeacherSession
import app.viva.model.Attempt
import app.viva.model.Evidence
import app.viva.model.KeyPoint
import app.viva.model.Transcript
import app.viva.model.Verdict
import app.viva.platform.AudioPlayer
import app.viva.playback.playbackWindow
import app.viva.ui.common.toUserMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.io.IOException

data class AttemptDetailUiState(
    val studentName: String,
    val isLoading: Boolean = true,
    val error: String? = null,
    val attempt: Attempt? = null,
    val keyPoints: List<KeyPoint> = emptyList(),
    /** Note being typed per key point, before it is saved with a verdict. */
    val notes: Map<String, String> = emptyMap(),
    val savingPointId: String? = null,
    val playing: Evidence? = null,
) {
    val transcript: Transcript get() = attempt?.transcript ?: Transcript(emptyList())

    /** Segments quoted as evidence, highlighted in the transcript. */
    val quotedSegmentIds: Set<String>
        get() = attempt?.review?.pointResults.orEmpty().flatMap { it.evidence }.map { it.segmentId }.toSet()
}

/** Which attempt to show: the matrix row the teacher clicked. */
data class AttemptRef(val attemptId: String, val topicId: String, val studentName: String)

/** One student's attempt with playback and the teacher's override control (SPEC 2.3, 6.3). */
class AttemptDetailViewModel(
    private val ref: AttemptRef,
    private val topics: TeacherRepository,
    private val review: ClassReviewRepository,
    private val session: TeacherSession,
    private val player: AudioPlayer,
    private val files: RecordingFiles,
) : ViewModel() {
    private val attemptId = ref.attemptId
    private val mutableState = MutableStateFlow(AttemptDetailUiState(studentName = ref.studentName))
    val state: StateFlow<AttemptDetailUiState> = mutableState.asStateFlow()
    private var audioLoaded = false

    init {
        load()
        viewModelScope.launch {
            player.isPlaying.collect { playing -> if (!playing) mutableState.update { it.copy(playing = null) } }
        }
    }

    fun load() {
        val classroom = session.classroom ?: return
        mutableState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val attempt = review.attempt(attemptId)
                val topic = topics.teacherTopics(classroom.id).firstOrNull { it.id == ref.topicId }
                mutableState.update { state ->
                    state.copy(
                        isLoading = false,
                        attempt = attempt,
                        keyPoints = topic?.keyPoints.orEmpty(),
                        notes = attempt.review?.pointResults.orEmpty()
                            .associate { it.keyPointId to it.teacherNote.orEmpty() },
                    )
                }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun onNoteChange(keyPointId: String, note: String) =
        mutableState.update { it.copy(notes = it.notes + (keyPointId to note)) }

    /** Saves the teacher's verdict for a point; `null` goes back to the AI verdict. */
    fun onOverride(keyPointId: String, verdict: Verdict?) {
        mutableState.update { it.copy(savingPointId = keyPointId, error = null) }
        viewModelScope.launch {
            try {
                val note = state.value.notes[keyPointId]?.takeIf { verdict != null }
                val updated = review.overridePoint(attemptId, keyPointId, verdict, note)
                mutableState.update { it.copy(attempt = updated, savingPointId = null) }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(savingPointId = null, error = e.message) }
            }
        }
    }

    fun onPlay(evidence: Evidence) {
        if (state.value.playing == evidence) {
            player.stop()
            return
        }
        viewModelScope.launch {
            try {
                if (!audioLoaded) {
                    val path = files.attemptAudioPath(attemptId)
                    if (!files.exists(path)) files.write(path, review.attemptAudio(attemptId))
                    player.load(path)
                    audioLoaded = true
                }
                val window = playbackWindow(evidence, state.value.transcript)
                player.play(window.fromMs, window.toMs)
                mutableState.update { it.copy(playing = evidence) }
            } catch (e: VivaApiException) {
                playbackFailed(e)
            } catch (e: IOException) {
                playbackFailed(e)
            } catch (e: IllegalStateException) {
                playbackFailed(e)
            }
        }
    }

    override fun onCleared() = player.stop()

    private fun playbackFailed(error: Exception) =
        mutableState.update { it.copy(playing = null, error = error.toUserMessage()) }
}
