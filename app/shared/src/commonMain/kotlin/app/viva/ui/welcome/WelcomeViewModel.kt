package app.viva.ui.welcome

import androidx.lifecycle.ViewModel
import app.viva.data.StudentSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class WelcomeUiState(val demoStarted: Boolean = false)

class WelcomeViewModel(private val session: StudentSession) : ViewModel() {
    private val mutableState = MutableStateFlow(WelcomeUiState())
    val state: StateFlow<WelcomeUiState> = mutableState.asStateFlow()

    /** Demo mode needs no server: the student goes straight to the bundled topics (SPEC 10). */
    fun onTryDemo() {
        session.startDemo()
        mutableState.update { it.copy(demoStarted = true) }
    }
}
