package app.viva.ui.intro

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.platform.MicPermission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IntroUiState(
    val isAsking: Boolean = false,
    val permissionDenied: Boolean = false,
    /** The microphone may be used; the screen moves on to recording. */
    val ready: Boolean = false,
)

class IntroViewModel(private val micPermission: MicPermission) : ViewModel() {
    private val mutableState = MutableStateFlow(IntroUiState())
    val state: StateFlow<IntroUiState> = mutableState.asStateFlow()

    fun onStart() {
        mutableState.update { it.copy(isAsking = true, permissionDenied = false) }
        viewModelScope.launch {
            val granted = micPermission.request()
            mutableState.update { it.copy(isAsking = false, permissionDenied = !granted, ready = granted) }
        }
    }

    /** Called after navigating to the recording screen, so coming back shows the Start button again. */
    fun onNavigated() = mutableState.update { it.copy(ready = false) }
}
