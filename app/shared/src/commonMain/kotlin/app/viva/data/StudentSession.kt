package app.viva.data

import app.viva.demo.DemoStudent
import app.viva.model.Student
import app.viva.student.DEFAULT_SERVER_URL
import app.viva.student.SelfEstimate
import app.viva.student.normalizeServerUrl
import com.russhwolf.settings.Settings

/** What the app remembers between launches: the server address and the joined student (SPEC 9). */
class StudentSession(private val settings: Settings, private val defaultServerUrl: String = DEFAULT_SERVER_URL) {
    var serverUrl: String
        get() = settings.getString(KEY_SERVER_URL, defaultServerUrl)
        set(value) = settings.putString(KEY_SERVER_URL, normalizeServerUrl(value, defaultServerUrl))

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

    /** The student's guess for an attempt, made while it was being checked (SPEC 5.9). */
    fun estimate(attemptId: String): SelfEstimate? = settings.getStringOrNull(KEY_ESTIMATE_PREFIX + attemptId)
        ?.let { name -> SelfEstimate.entries.firstOrNull { it.name == name } }

    fun saveEstimate(attemptId: String, estimate: SelfEstimate) =
        settings.putString(KEY_ESTIMATE_PREFIX + attemptId, estimate.name)

    /** Forgets the class, the guesses and demo mode. The server address is kept. */
    fun leaveClass() {
        listOf(KEY_STUDENT_ID, KEY_CLASS_ID, KEY_DISPLAY_NAME, KEY_DEMO).forEach(settings::remove)
        settings.keys.filter { it.startsWith(KEY_ESTIMATE_PREFIX) }.forEach(settings::remove)
    }

    /** Forgets everything, the server address included (Settings › Reset local data). */
    fun reset() {
        leaveClass()
        settings.remove(KEY_SERVER_URL)
    }

    private companion object {
        const val KEY_SERVER_URL = "serverUrl"
        const val KEY_STUDENT_ID = "studentId"
        const val KEY_CLASS_ID = "classId"
        const val KEY_DISPLAY_NAME = "displayName"
        const val KEY_DEMO = "demo"
        const val KEY_ESTIMATE_PREFIX = "estimate."
    }
}
