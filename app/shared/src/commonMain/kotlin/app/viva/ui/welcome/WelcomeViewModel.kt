package app.viva.ui.welcome

import androidx.lifecycle.ViewModel
import app.viva.data.JoinedClass
import app.viva.data.OpenedClass
import app.viva.data.StudentSession
import app.viva.data.TeacherSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** A class remembered on this device: joined as a student or opened as a teacher. */
sealed interface SavedClass {
    val title: String
    val subtitle: String

    data class AsStudent(val joined: JoinedClass) : SavedClass {
        override val title get() = joined.joinCode
        override val subtitle get() = joined.student.displayName
    }

    data class AsTeacher(val opened: OpenedClass) : SavedClass {
        override val title get() = opened.classroom.name
        override val subtitle get() = "Teacher"
    }
}

/** Where the welcome screen goes after a choice. */
enum class WelcomeDestination { STUDENT_TOPICS, TEACHER_TOPICS }

data class WelcomeUiState(val classes: List<SavedClass> = emptyList(), val destination: WelcomeDestination? = null)

class WelcomeViewModel(private val session: StudentSession, private val teacherSession: TeacherSession) : ViewModel() {
    private val mutableState = MutableStateFlow(WelcomeUiState(classes = savedClasses()))
    val state: StateFlow<WelcomeUiState> = mutableState.asStateFlow()

    /** Demo mode needs no server: the student goes straight to the bundled topics (SPEC 10). */
    fun onTryDemo() {
        session.startDemo()
        mutableState.update { it.copy(destination = WelcomeDestination.STUDENT_TOPICS) }
    }

    /** Opens a remembered class without its code or key. */
    fun onOpen(saved: SavedClass) {
        val destination = when (saved) {
            is SavedClass.AsStudent -> {
                teacherSession.close()
                session.open(saved.joined)
                WelcomeDestination.STUDENT_TOPICS
            }

            is SavedClass.AsTeacher -> {
                session.leaveClass()
                teacherSession.open(saved.opened)
                WelcomeDestination.TEACHER_TOPICS
            }
        }
        mutableState.update { it.copy(destination = destination) }
    }

    fun onRemove(saved: SavedClass) {
        when (saved) {
            is SavedClass.AsStudent -> session.forget(saved.joined)
            is SavedClass.AsTeacher -> teacherSession.forget(saved.opened)
        }
        mutableState.update { it.copy(classes = savedClasses()) }
    }

    private fun savedClasses(): List<SavedClass> =
        teacherSession.openedClasses.map(SavedClass::AsTeacher) + session.joinedClasses.map(SavedClass::AsStudent)
}
