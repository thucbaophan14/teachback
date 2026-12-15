package app.viva.server.storage

import app.viva.model.StudentFeedback
import app.viva.model.VivaJson
import java.io.File

/** Student feedback in SQLite, voice notes as `<feedbackId>.wav` files in [audioDir]. */
class FeedbackRepository(private val db: Database, private val audioDir: File) {
    init {
        audioDir.mkdirs()
    }

    fun save(feedback: StudentFeedback) = db.update(
        "INSERT OR REPLACE INTO feedback (id, topic_id, created_at, json) VALUES (?, ?, ?, ?)",
        feedback.id,
        feedback.topicId,
        feedback.createdAt,
        VivaJson.encodeToString(StudentFeedback.serializer(), feedback),
    )

    /** Feedback on one topic, newest first. */
    fun byTopic(topicId: String): List<StudentFeedback> =
        db.query("SELECT json FROM feedback WHERE topic_id = ? ORDER BY created_at DESC", topicId) {
            VivaJson.decodeFromString(StudentFeedback.serializer(), it.getString("json"))
        }

    fun audioFile(feedbackId: String): File = File(audioDir, "$feedbackId.wav")
}
