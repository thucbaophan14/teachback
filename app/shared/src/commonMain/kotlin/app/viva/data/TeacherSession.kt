package app.viva.data

import app.viva.model.Classroom
import app.viva.model.VivaJson
import com.russhwolf.settings.Settings
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/** A class a teacher has opened on this device, with its teacher key, so it opens again without the key. */
@Serializable
data class OpenedClass(val classroom: Classroom, val token: String)

/** The class a teacher has open on this device and its teacher key (SPEC 9). */
class TeacherSession(private val settings: Settings) {
    val classroom: Classroom?
        get() {
            val id = settings.getStringOrNull(KEY_CLASS_ID) ?: return null
            return Classroom(
                id = id,
                name = settings.getString(KEY_CLASS_NAME, ""),
                joinCode = settings.getString(KEY_JOIN_CODE, ""),
            )
        }

    /** Sent as `X-Teacher-Token` on teacher calls; `null` when no class is open. */
    val token: String? get() = settings.getStringOrNull(KEY_TOKEN)

    /** Every class opened on this device, the most recent first. */
    val openedClasses: List<OpenedClass>
        get() = settings.getStringOrNull(KEY_OPENED)
            ?.let { runCatching { VivaJson.decodeFromString(OpenedListSerializer, it) }.getOrNull() }
            .orEmpty()

    /** Opens [classroom] and remembers it. */
    fun open(classroom: Classroom, token: String) {
        settings.putString(KEY_CLASS_ID, classroom.id)
        settings.putString(KEY_CLASS_NAME, classroom.name)
        settings.putString(KEY_JOIN_CODE, classroom.joinCode)
        settings.putString(KEY_TOKEN, token)
        val opened = OpenedClass(classroom, token)
        saveOpened(listOf(opened) + openedClasses.filter { it.classroom.id != classroom.id })
    }

    /** Opens a class opened earlier. */
    fun open(opened: OpenedClass) = open(opened.classroom, opened.token)

    /** Only the key, while checking which class it opens. */
    fun useKey(token: String) = settings.putString(KEY_TOKEN, token)

    /** Closes the open class. Opened classes are kept. */
    fun close() {
        listOf(KEY_CLASS_ID, KEY_CLASS_NAME, KEY_JOIN_CODE, KEY_TOKEN).forEach(settings::remove)
    }

    /** Removes a class from the list; it is closed too if it was open. */
    fun forget(opened: OpenedClass) {
        saveOpened(openedClasses - opened)
        if (classroom?.id == opened.classroom.id) close()
    }

    /** Forgets every class and key (Settings › Reset local data). */
    fun reset() {
        close()
        settings.remove(KEY_OPENED)
    }

    private fun saveOpened(classes: List<OpenedClass>) =
        settings.putString(KEY_OPENED, VivaJson.encodeToString(OpenedListSerializer, classes))

    private companion object {
        const val KEY_CLASS_ID = "teacher.classId"
        const val KEY_CLASS_NAME = "teacher.className"
        const val KEY_JOIN_CODE = "teacher.joinCode"
        const val KEY_TOKEN = "teacher.token"
        const val KEY_OPENED = "teacher.openedClasses"
        val OpenedListSerializer = ListSerializer(OpenedClass.serializer())
    }
}
