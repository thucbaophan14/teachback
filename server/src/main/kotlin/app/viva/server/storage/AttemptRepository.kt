package app.viva.server.storage

import app.viva.model.Attempt
import app.viva.model.VivaJson
import java.io.File
import java.sql.ResultSet

/** Attempts in SQLite, recordings as `<attemptId>.wav` files in [audioDir]. */
class AttemptRepository(private val db: Database, val audioDir: File) {
    init {
        audioDir.mkdirs()
    }

    fun save(attempt: Attempt) = db.update(
        "INSERT OR REPLACE INTO attempts (id, student_id, created_at, json) VALUES (?, ?, ?, ?)",
        attempt.id,
        attempt.studentId,
        attempt.createdAt,
        VivaJson.encodeToString(Attempt.serializer(), attempt),
    )

    fun byId(id: String): Attempt? = db.querySingle("SELECT json FROM attempts WHERE id = ?", id) { it.toAttempt() }

    fun byStudent(studentId: String): List<Attempt> =
        db.query("SELECT json FROM attempts WHERE student_id = ? ORDER BY created_at DESC", studentId) {
            it.toAttempt()
        }

    /** Attempts for one topic. The topic id lives in the JSON, which is fine at classroom scale. */
    fun byTopic(topicId: String): List<Attempt> = all().filter { it.topicId == topicId }

    fun all(): List<Attempt> = db.query("SELECT json FROM attempts") { it.toAttempt() }

    /** Applies [change] to the stored attempt and saves it atomically. Returns the new value. */
    fun update(id: String, change: (Attempt) -> Attempt): Attempt? = db.transaction {
        byId(id)?.let(change)?.also(::save)
    }

    fun audioFile(attemptId: String): File = File(audioDir, "$attemptId.wav")

    fun followUpAudioFile(attemptId: String): File = File(audioDir, "$attemptId-follow-up.wav")

    private fun ResultSet.toAttempt() = VivaJson.decodeFromString(Attempt.serializer(), getString("json"))
}
