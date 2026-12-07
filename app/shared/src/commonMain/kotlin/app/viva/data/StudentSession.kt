package app.viva.data

import app.viva.demo.DemoStudent
import app.viva.model.Student
import app.viva.model.VivaJson
import app.viva.student.DEFAULT_SERVER_URL
import app.viva.student.SelfEstimate
import app.viva.student.normalizeServerUrl
import com.russhwolf.settings.Settings
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/** A class this device has joined, so the student can open it again without the code. */
@Serializable
data class JoinedClass(val student: Student, val joinCode: String)

/** What the app remembers between launches: the server address and the joined students (SPEC 9). */
class StudentSession(private val settings: Settings, private val defaultServerUrl: String = DEFAULT_SERVER_URL) {
    var serverUrl: String
        get() = settings.getString(KEY_SERVER_URL, defaultServerUrl)
        set(value) = settings.putString(KEY_SERVER_URL, normalizeServerUrl(value, defaultServerUrl))

    /** The student whose class is open, or `null` when none is. */
    val student: Student?
        get() {
            val id = settings.getStringOrNull(KEY_STUDENT_ID) ?: return null
            return Student(
                id = id,
                classId = settings.getString(KEY_CLASS_ID, ""),
                displayName = settings.getString(KEY_DISPLAY_NAME, ""),
            )
        }

    /** Every class joined on this device, the most recent first. */
    val joinedClasses: List<JoinedClass>
        get() = settings.getStringOrNull(KEY_JOINED)
            ?.let { runCatching { VivaJson.decodeFromString(JoinedListSerializer, it) }.getOrNull() }
            .orEmpty()

    /** Demo mode (SPEC 10): bundled topics and prepared results, no server. */
    val isDemo: Boolean get() = settings.getBoolean(KEY_DEMO, false)

    fun startDemo() {
        open(DemoStudent)
        settings.putBoolean(KEY_DEMO, true)
    }

    /** Opens the class returned by `/classes/join` and remembers it, replacing an earlier join of the same class. */
    fun saveStudent(student: Student, joinCode: String) {
        open(student)
        saveJoined(
            listOf(JoinedClass(student, joinCode)) + joinedClasses.filter {
                it.student.classId != student.classId
            },
        )
    }

    /** Opens a class joined earlier. */
    fun open(joined: JoinedClass) {
        settings.remove(KEY_DEMO)
        open(joined.student)
    }

    /** Removes a class from the list; it is closed too if it was open. */
    fun forget(joined: JoinedClass) {
        saveJoined(joinedClasses - joined)
        if (student == joined.student) leaveClass()
    }

    /** The student's guess for an attempt, made while it was being checked (SPEC 5.9). */
    fun estimate(attemptId: String): SelfEstimate? = settings.getStringOrNull(KEY_ESTIMATE_PREFIX + attemptId)
        ?.let { name -> SelfEstimate.entries.firstOrNull { it.name == name } }

    fun saveEstimate(attemptId: String, estimate: SelfEstimate) =
        settings.putString(KEY_ESTIMATE_PREFIX + attemptId, estimate.name)

    /** Closes the open class and leaves demo mode. Joined classes and guesses are kept. */
    fun leaveClass() {
        listOf(KEY_STUDENT_ID, KEY_CLASS_ID, KEY_DISPLAY_NAME, KEY_DEMO).forEach(settings::remove)
    }

    /** Forgets everything: joined classes, guesses and the server address (Settings › Reset local data). */
    fun reset() {
        leaveClass()
        settings.remove(KEY_JOINED)
        settings.remove(KEY_SERVER_URL)
        settings.keys.filter { it.startsWith(KEY_ESTIMATE_PREFIX) }.forEach(settings::remove)
    }

    private fun open(student: Student) {
        settings.putString(KEY_STUDENT_ID, student.id)
        settings.putString(KEY_CLASS_ID, student.classId)
        settings.putString(KEY_DISPLAY_NAME, student.displayName)
    }

    private fun saveJoined(classes: List<JoinedClass>) =
        settings.putString(KEY_JOINED, VivaJson.encodeToString(JoinedListSerializer, classes))

    private companion object {
        const val KEY_SERVER_URL = "serverUrl"
        const val KEY_STUDENT_ID = "studentId"
        const val KEY_CLASS_ID = "classId"
        const val KEY_DISPLAY_NAME = "displayName"
        const val KEY_DEMO = "demo"
        const val KEY_JOINED = "joinedClasses"
        const val KEY_ESTIMATE_PREFIX = "estimate."
        val JoinedListSerializer = ListSerializer(JoinedClass.serializer())
    }
}
