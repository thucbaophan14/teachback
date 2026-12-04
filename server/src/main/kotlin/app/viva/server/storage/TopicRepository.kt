package app.viva.server.storage

import app.viva.model.Topic
import app.viva.model.VivaJson
import java.sql.ResultSet

class TopicRepository(private val db: Database) {
    fun save(topic: Topic) = db.update(
        "INSERT OR REPLACE INTO topics (id, class_id, json) VALUES (?, ?, ?)",
        topic.id,
        topic.classId,
        VivaJson.encodeToString(Topic.serializer(), topic),
    )

    fun delete(id: String) = db.update("DELETE FROM topics WHERE id = ?", id)

    fun byId(id: String): Topic? = db.querySingle("SELECT json FROM topics WHERE id = ?", id) { it.toTopic() }

    fun byClass(classId: String): List<Topic> =
        db.query("SELECT json FROM topics WHERE class_id = ? ORDER BY rowid", classId) { it.toTopic() }

    private fun ResultSet.toTopic() = VivaJson.decodeFromString(Topic.serializer(), getString("json"))
}
