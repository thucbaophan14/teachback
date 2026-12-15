package app.viva.ui.result

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.data.RecordingFiles
import app.viva.model.AnalogyCheck
import app.viva.model.Attempt
import app.viva.model.Evidence
import app.viva.model.FollowUp
import app.viva.model.Review
import app.viva.model.Segment
import app.viva.model.Transcript
import app.viva.platform.AudioPlayer
import app.viva.platform.TextSpeaker
import app.viva.playback.playbackWindow
import app.viva.student.AttemptProgress
import app.viva.student.Calibration
import app.viva.student.NumberedPoint
import app.viva.student.PointChange
import app.viva.student.SelfEstimate
import app.viva.student.calibrate
import app.viva.student.cardsForStudent
import app.viva.student.previousAttempt
import app.viva.student.progressSince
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
    /** Who recorded the attempt; the tutor only answers them. */
    val studentId: String = "",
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
    /** Compared with the previous try at this topic; `null` for a first try (SPEC 5.8). */
    val progress: AttemptProgress? = null,
    /** How each key point changed since the previous try, by key point id. */
    val changes: Map<String, PointChange> = emptyMap(),
    /** The student's guess made while waiting, compared with the score; `null` when skipped (SPEC 5.9). */
    val selfCheck: SelfCheck? = null,
    /** `true` once, right after the student answered the follow-up, so the screen scrolls to its feedback. */
    val scrollToFollowUp: Boolean = false,
    /** Whether the device can read the follow-up question aloud. */
    val canSpeak: Boolean = false,
    val isSpeakingFollowUp: Boolean = false,
)

/** How the result screen was opened. */
data class ResultOptions(
    /** Demo mode shows a prepared result, and says so (SPEC 10). */
    val isDemo: Boolean = false,
    /** The guess the student made while waiting, if any (SPEC 5.9). */
    val estimate: SelfEstimate? = null,
    /** Set when this result opens right after answering the follow-up question. */
    val focusFollowUp: Boolean = false,
)

data class SelfCheck(val estimate: SelfEstimate, val calibration: Calibration)

/** Shows a graded attempt and plays the recording around each evidence quote (SPEC 5.5, 6.2). */
class ResultViewModel(
    private val attemptId: String,
    private val repository: VivaRepository,
    private val player: AudioPlayer,
    private val files: RecordingFiles,
    private val speaker: TextSpeaker,
    private val options: ResultOptions = ResultOptions(),
) : ViewModel() {
    private val mutableState =
        MutableStateFlow(ResultUiState(isDemo = options.isDemo, canSpeak = speaker.isAvailable))
    val state: StateFlow<ResultUiState> = mutableState.asStateFlow()
    private var transcript = Transcript(emptyList())
    private var audioLoaded = false

    init {
        load()
        viewModelScope.launch {
            player.isPlaying.collect { playing -> if (!playing) mutableState.update { it.copy(playing = null) } }
        }
        viewModelScope.launch {
            speaker.isSpeaking.collect { speaking -> mutableState.update { it.copy(isSpeakingFollowUp = speaking) } }
        }
    }

    fun load() {
        mutableState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val attempt = repository.attempt(attemptId)
                val review = checkNotNull(attempt.review) { "This attempt has no result yet." }
                transcript = attempt.transcript ?: Transcript(emptyList())
                val progress = progressSincePreviousTry(attempt, review)
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        studentId = attempt.studentId,
                        scorePercent = review.scorePercent,
                        summary = review.summary,
                        cards = review.cardsForStudent(),
                        analogies = review.analogies,
                        segments = transcript.segments,
                        followUp = attempt.followUp,
                        scrollToFollowUp = options.focusFollowUp && attempt.followUp != null,
                        progress = progress,
                        selfCheck = options.estimate?.let { guess ->
                            SelfCheck(guess, calibrate(guess, review.scorePercent))
                        },
                        changes = progress?.points?.associate { point -> point.keyPointId to point.change }.orEmpty(),
                    )
                }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isLoading = false, error = e.message) }
            } catch (e: IllegalStateException) {
                mutableState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    /** Best effort: without the history the result is still shown, just without the comparison. */
    private suspend fun progressSincePreviousTry(attempt: Attempt, review: Review): AttemptProgress? = try {
        previousAttempt(attempt, repository.studentAttempts(attempt.studentId))?.review?.let {
            progressSince(it, review)
        }
    } catch (_: VivaApiException) {
        null
    }

    fun onTabSelected(tab: ResultTab) = mutableState.update { it.copy(tab = tab) }

    /** The screen calls this once it has scrolled, so going back to it later does not scroll again. */
    fun onScrolledToFollowUp() = mutableState.update { it.copy(scrollToFollowUp = false) }

    /** Reads the follow-up question aloud, or stops reading. Stops any quote that is playing. */
    fun onSpeakFollowUp() {
        val question = state.value.followUp?.question ?: return
        if (state.value.isSpeakingFollowUp) {
            speaker.stop()
            return
        }
        player.stop()
        speaker.speak(question)
    }

    /** Stops the voice before the student starts recording an answer. */
    fun onAnswerFollowUp() = speaker.stop()

    /** Plays the quote, or stops it when it is already playing. */
    fun onPlay(evidence: Evidence) {
        if (state.value.playing == evidence) {
            player.stop()
            return
        }
        speaker.stop()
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

    override fun onCleared() {
        player.stop()
        speaker.stop()
    }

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
