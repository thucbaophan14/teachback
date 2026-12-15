package app.viva.server.storage

import app.viva.model.TutorMessage
import app.viva.model.TutorRole

/** Every tutor question and answer, so feedback on the tutor can be read next to the chat it rates. */
class TutorLogRepository(private val db: Database) {
    fun add(attemptId: String, createdAt: Long, question: String, answer: String) = db.transaction {
        insert(attemptId, createdAt, TutorMessage(TutorRole.STUDENT, question))
        insert(attemptId, createdAt, TutorMessage(TutorRole.TUTOR, answer))
    }

    /** The last [limit] messages on [attemptId] up to [time], oldest first. */
    fun before(attemptId: String, time: Long, limit: Int): List<TutorMessage> = db.query(
        "SELECT role, text FROM tutor_messages WHERE attempt_id = ? AND created_at <= ? ORDER BY seq DESC LIMIT ?",
        attemptId,
        time,
        limit,
    ) { TutorMessage(TutorRole.valueOf(it.getString("role")), it.getString("text")) }.reversed()

    private fun insert(attemptId: String, createdAt: Long, message: TutorMessage) = db.update(
        "INSERT INTO tutor_messages (attempt_id, created_at, role, text) VALUES (?, ?, ?, ?)",
        attemptId,
        createdAt,
        message.role.name,
        message.text,
    )
}
