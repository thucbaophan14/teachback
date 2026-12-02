package app.viva.data

import app.viva.model.Classroom
import com.russhwolf.settings.Settings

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

    fun open(classroom: Classroom, token: String) {
        settings.putString(KEY_CLASS_ID, classroom.id)
        settings.putString(KEY_CLASS_NAME, classroom.name)
        settings.putString(KEY_JOIN_CODE, classroom.joinCode)
        settings.putString(KEY_TOKEN, token)
    }

    /** Only the key, while checking which class it opens. */
    fun useKey(token: String) = settings.putString(KEY_TOKEN, token)

    fun close() {
        listOf(KEY_CLASS_ID, KEY_CLASS_NAME, KEY_JOIN_CODE, KEY_TOKEN).forEach(settings::remove)
    }

    private companion object {
        const val KEY_CLASS_ID = "teacher.classId"
        const val KEY_CLASS_NAME = "teacher.className"
        const val KEY_JOIN_CODE = "teacher.joinCode"
        const val KEY_TOKEN = "teacher.token"
    }
}
