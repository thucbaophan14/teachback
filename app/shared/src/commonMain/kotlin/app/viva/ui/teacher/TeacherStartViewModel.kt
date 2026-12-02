package app.viva.ui.teacher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.viva.api.TeacherRepository
import app.viva.api.VivaApiException
import app.viva.data.StudentSession
import app.viva.data.TeacherSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TeacherStartUiState(
    val className: String = "",
    val teacherKey: String = "",
    val serverUrl: String = "",
    val isBusy: Boolean = false,
    val error: String? = null,
    val opened: Boolean = false,
)

/** Creates a class, or opens an existing one with its teacher key (SPEC 6.3). */
class TeacherStartViewModel(
    private val repository: TeacherRepository,
    private val teacherSession: TeacherSession,
    private val studentSession: StudentSession,
) : ViewModel() {
    private val mutableState = MutableStateFlow(TeacherStartUiState(serverUrl = studentSession.serverUrl))
    val state: StateFlow<TeacherStartUiState> = mutableState.asStateFlow()

    fun onClassNameChange(value: String) = mutableState.update { it.copy(className = value, error = null) }

    fun onTeacherKeyChange(value: String) = mutableState.update { it.copy(teacherKey = value, error = null) }

    fun onServerUrlChange(value: String) = mutableState.update { it.copy(serverUrl = value, error = null) }

    fun onCreate() {
        val name = state.value.className.trim()
        if (name.isEmpty()) {
            mutableState.update { it.copy(error = "Enter a class name.") }
            return
        }
        run {
            val created = repository.createClass(name)
            teacherSession.open(created.classroom, created.teacherToken)
        }
    }

    fun onOpen() {
        val key = state.value.teacherKey.trim()
        if (key.isEmpty()) {
            mutableState.update { it.copy(error = "Enter your teacher key.") }
            return
        }
        run {
            teacherSession.useKey(key)
            val classroom = try {
                repository.openClass()
            } catch (e: VivaApiException) {
                teacherSession.close()
                throw e
            }
            teacherSession.open(classroom, key)
        }
    }

    private fun run(action: suspend () -> Unit) {
        studentSession.serverUrl = state.value.serverUrl
        mutableState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            try {
                action()
                mutableState.update { it.copy(isBusy = false, opened = true) }
            } catch (e: VivaApiException) {
                mutableState.update { it.copy(isBusy = false, error = e.message) }
            }
        }
    }
}
