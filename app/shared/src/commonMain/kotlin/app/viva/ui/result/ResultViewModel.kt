package app.viva.ui.result

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.data.RecordingFiles
import app.viva.model.AnalogyCheck
import app.viva.model.Evidence
import app.viva.model.FollowUp
import app.viva.model.Segment
import app.viva.model.Transcript
import app.viva.platform.AudioPlayer
import app.viva.playback.playbackWindow
import app.viva.student.NumberedPoint
import app.viva.student.cardsForStudent
import app.viva.ui.common.toUserMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.io.IOException

enum class ResultTab { FEEDBACK, TRANSCRIPT }

data class ResultUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val scorePercent: Int = 0,
    val summary: String = "",
    val cards: List<NumberedPoint> = emptyList(),
    val analogies: List<AnalogyCheck> = emptyList(),
    val segments: List<Segment> = emptyList(),
    val followUp: FollowUp? = null,
    val tab: ResultTab = ResultTab.FEEDBACK,
    /** The quote being played, so its button can show a stop state. */
    val playing: Evidence? = null,
    val playbackError: String? = null,
    /** Demo mode shows a prepared result, and says so (SPEC 10). */
    val isDemo: Boolean = false,
)

/** Shows a graded attempt and plays the recording around each evidence quote (SPEC 5.5, 6.2). */
class ResultViewModel(
    private val attemptId: String,
    private val repository: VivaRepository,
    private val player: AudioPlayer,
    private val files: RecordingFiles,
    isDemo: Boolean = false,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ResultUiState(isDemo = isDemo))
    val state: StateFlow<ResultUiState> = mutableState.asStateFlow()
    private var transcript = Transcript(emptyList())
    private var audioLoaded = false

    init {
        load()
        viewModelScope.launch {
            player.isPlaying.collect { playing -> if (!playing) mutableState.update { it.copy(playing = null) } }
        }
    }

    fun load() {
        mutableState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val attempt = repository.attempt(attemptId)
                val review = checkNotNull(attempt.review) { "This attempt has no result yet." }
                transcript = attempt.transcript ?: Transcript(emptyList())
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        scorePercent = review.scorePercent,
                        summary = review.summary,
                        cards = review.cardsForStudent(),
                        analogies = review.analogies,
                        segments = transcript.segments,
                        followUp = attempt.followUp,
                    )
                }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isLoading = false, error = e.message) }
            } catch (e: IllegalStateException) {
                mutableState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun onTabSelected(tab: ResultTab) = mutableState.update { it.copy(tab = tab) }

    /** Plays the quote, or stops it when it is already playing. */
    fun onPlay(evidence: Evidence) {
        if (state.value.playing == evidence) {
            player.stop()
            return
        }
        mutableState.update { it.copy(playbackError = null) }
        viewModelScope.launch {
            try {
                ensureAudioLoaded()
                val window = playbackWindow(evidence, transcript)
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

    /** Plays the sentence that contains an analogy. */
    fun onPlayAnalogy(analogy: AnalogyCheck) = onPlay(Evidence(analogy.segmentId, analogy.quote, analogy.startMs))

    override fun onCleared() = player.stop()

    /** Uses the local copy of the recording, or downloads it once (for example after reinstalling). */
    private suspend fun ensureAudioLoaded() {
        if (audioLoaded) return
        val path = files.attemptAudioPath(attemptId)
        if (!files.exists(path)) files.write(path, repository.attemptAudio(attemptId))
        player.load(path)
        audioLoaded = true
    }

    private fun playbackFailed(error: Exception) =
        mutableState.update { it.copy(playing = null, playbackError = error.toUserMessage()) }
}
