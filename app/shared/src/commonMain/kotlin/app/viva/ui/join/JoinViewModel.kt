package app.viva.ui.join

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.data.StudentSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class JoinUiState(
    val joinCode: String = "",
    val displayName: String = "",
    val serverUrl: String = "",
    val isJoining: Boolean = false,
    val error: String? = null,
    val joined: Boolean = false,
) {
    val canJoin: Boolean get() = joinCode.isNotBlank() && displayName.isNotBlank() && !isJoining
}

class JoinViewModel(private val repository: VivaRepository, private val session: StudentSession) : ViewModel() {
    private val mutableState = MutableStateFlow(JoinUiState(serverUrl = session.serverUrl))
    val state: StateFlow<JoinUiState> = mutableState.asStateFlow()

    fun onJoinCodeChange(value: String) = mutableState.update { it.copy(joinCode = value.uppercase(), error = null) }

    fun onDisplayNameChange(value: String) = mutableState.update { it.copy(displayName = value, error = null) }

    fun onServerUrlChange(value: String) = mutableState.update { it.copy(serverUrl = value, error = null) }

    fun onJoin() {
        val current = state.value
        if (!current.canJoin) return
        mutableState.update { it.copy(isJoining = true, error = null) }
        session.serverUrl = current.serverUrl
        viewModelScope.launch {
            try {
                val student = repository.joinClass(current.joinCode.trim(), current.displayName.trim())
                session.saveStudent(student, current.joinCode.trim().uppercase())
                mutableState.update { it.copy(isJoining = false, joined = true) }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isJoining = false, error = e.message) }
            }
        }
    }
}
