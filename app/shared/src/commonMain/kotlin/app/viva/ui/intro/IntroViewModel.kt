package app.viva.ui.intro

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.model.OutlineSection
import app.viva.platform.MicPermission
import app.viva.ui.common.toUserMessage
import app.viva.ui.record.OutlineSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IntroUiState(
    /** The parts the student will explain, in order. Empty when the topic has none. */
    val sections: List<OutlineSection> = emptyList(),
    val isLoadingOutline: Boolean = false,
    /** Why the outline could not be shown. The student can still start. */
    val outlineError: String? = null,
    val isAsking: Boolean = false,
    val permissionDenied: Boolean = false,
    /** The microphone may be used; the screen moves on to recording. */
    val ready: Boolean = false,
)

/**
 * The screen before recording: the student reads what to cover and how the recording screen works,
 * and the timer starts only when they say they are ready.
 */
class IntroViewModel(private val micPermission: MicPermission, private val outline: OutlineSource? = null) :
    ViewModel() {
    private val mutableState = MutableStateFlow(IntroUiState(isLoadingOutline = outline != null))
    val state: StateFlow<IntroUiState> = mutableState.asStateFlow()

    init {
        outline?.let { source -> viewModelScope.launch { load(source) } }
    }

    fun onStart() {
        mutableState.update { it.copy(isAsking = true, permissionDenied = false) }
        viewModelScope.launch {
            val granted = micPermission.request()
            mutableState.update { it.copy(isAsking = false, permissionDenied = !granted, ready = granted) }
        }
    }

    /** Called after navigating to the recording screen, so coming back shows the Start button again. */
    fun onNavigated() = mutableState.update { it.copy(ready = false) }

    private suspend fun load(source: OutlineSource) {
        try {
            val sections = source.outline()
            mutableState.update { it.copy(sections = sections, isLoadingOutline = false) }
        } catch (e: VivaApiException) {
            mutableState.update {
                it.copy(
                    isLoadingOutline = false,
                    outlineError = "The outline could not be loaded. ${e.toUserMessage()}",
                )
            }
        }
    }
}
