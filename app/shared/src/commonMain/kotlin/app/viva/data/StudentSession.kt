package app.viva.data

import app.viva.demo.DemoStudent
import app.viva.model.Student
import app.viva.student.DEFAULT_SERVER_URL
import app.viva.student.normalizeServerUrl
import com.russhwolf.settings.Settings

/** What the app remembers between launches: the server address and the joined student (SPEC 9). */
class StudentSession(private val settings: Settings) {
    var serverUrl: String
        get() = settings.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL)
        set(value) = settings.putString(KEY_SERVER_URL, normalizeServerUrl(value))

    /** The student returned by `/classes/join`, or `null` before joining. */
    val student: Student?
        get() {
            val id = settings.getStringOrNull(KEY_STUDENT_ID) ?: return null
            return Student(
                id = id,
                classId = settings.getString(KEY_CLASS_ID, ""),
                displayName = settings.getString(KEY_DISPLAY_NAME, ""),
            )
        }

    /** Demo mode (SPEC 10): bundled topics and prepared results, no server. */
    val isDemo: Boolean get() = settings.getBoolean(KEY_DEMO, false)

    fun startDemo() {
        saveStudent(DemoStudent)
        settings.putBoolean(KEY_DEMO, true)
    }

    fun saveStudent(student: Student) {
        settings.putString(KEY_STUDENT_ID, student.id)
        settings.putString(KEY_CLASS_ID, student.classId)
        settings.putString(KEY_DISPLAY_NAME, student.displayName)
    }

    /** Forgets the class and leaves demo mode. The server address is kept. */
    fun leaveClass() {
        listOf(KEY_STUDENT_ID, KEY_CLASS_ID, KEY_DISPLAY_NAME, KEY_DEMO).forEach(settings::remove)
    }

    private companion object {
        const val KEY_SERVER_URL = "serverUrl"
        const val KEY_STUDENT_ID = "studentId"
        const val KEY_CLASS_ID = "classId"
        const val KEY_DISPLAY_NAME = "displayName"
        const val KEY_DEMO = "demo"
    }
}
