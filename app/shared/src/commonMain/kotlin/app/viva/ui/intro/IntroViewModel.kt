package app.viva.ui.intro

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.platform.MicPermission
import app.viva.ui.record.OutlineSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IntroUiState(
    /** The outline headings the student will explain, in order. Empty when the topic has none. */
    val headings: List<String> = emptyList(),
    val isAsking: Boolean = false,
    val permissionDenied: Boolean = false,
    /** The microphone may be used; the screen moves on to recording. */
    val ready: Boolean = false,
)

/** The screen before recording: shows the outline headings, and the timer starts only on Start. */
class IntroViewModel(private val micPermission: MicPermission, private val outline: OutlineSource? = null) :
    ViewModel() {
    private val mutableState = MutableStateFlow(IntroUiState())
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

    /** Without an outline the screen shows only the title, so a failed load needs no message. */
    private suspend fun load(source: OutlineSource) {
        try {
            val headings = source.outline().map { it.heading }
            mutableState.update { it.copy(headings = headings) }
        } catch (_: VivaApiException) {
            return
        }
    }
}
