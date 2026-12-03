package app.viva.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.data.RecordingFiles
import app.viva.data.StudentSession
import app.viva.data.TeacherSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.io.IOException

data class SettingsUiState(
    val serverUrl: String,
    val isChecking: Boolean = false,
    /** Result of the last connection check. */
    val status: String? = null,
    val statusIsError: Boolean = false,
    val resetDone: Boolean = false,
)

/** Server address and local data (SPEC 6.1). */
class SettingsViewModel(
    private val server: VivaRepository,
    private val session: StudentSession,
    private val teacherSession: TeacherSession,
    private val files: RecordingFiles,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsUiState(serverUrl = session.serverUrl))
    val state: StateFlow<SettingsUiState> = mutableState.asStateFlow()

    fun onServerUrlChange(value: String) = mutableState.update { it.copy(serverUrl = value, status = null) }

    /** Saves the address and checks that a Viva server answers there. */
    fun onSaveAndCheck() {
        session.serverUrl = state.value.serverUrl
        mutableState.update { it.copy(serverUrl = session.serverUrl, isChecking = true, status = null) }
        viewModelScope.launch {
            val checked = try {
                val health = server.health()
                state.value.copy(status = "Connected. The server runs in ${health.aiMode} mode.", statusIsError = false)
            } catch (e: VivaApiException) {
                state.value.copy(status = e.message, statusIsError = true)
            }
            mutableState.value = checked.copy(isChecking = false)
        }
    }

    /** Leaves the class, closes the teacher class, forgets the server address and deletes recordings. */
    fun onReset() {
        session.reset()
        teacherSession.close()
        try {
            files.deleteAll()
        } catch (_: IOException) {
            // The recordings live in the cache folder, which the system clears anyway.
        }
        mutableState.update { SettingsUiState(serverUrl = session.serverUrl, resetDone = true) }
    }
}
