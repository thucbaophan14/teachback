package app.viva.server.storage

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet

/**
 * One SQLite connection shared by the repositories. Access is serialized with [lock]; the server
 * handles a classroom of students, so a single connection is enough.
 */
class Database(dataDir: File) : AutoCloseable {
    private val connection: Connection = DriverManager.getConnection("jdbc:sqlite:${File(dataDir, "viva.db").path}")
    private val lock = Any()

    init {
        SCHEMA.forEach { sql -> connection.createStatement().use { it.executeUpdate(sql) } }
    }

    fun update(sql: String, vararg params: Any): Unit = synchronized(lock) {
        connection.prepareStatement(sql).use { statement ->
            params.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            statement.executeUpdate()
        }
    }

    fun <T> query(sql: String, vararg params: Any, map: (ResultSet) -> T): List<T> = synchronized(lock) {
        connection.prepareStatement(sql).use { statement ->
            params.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            statement.executeQuery().use { rows ->
                buildList { while (rows.next()) add(map(rows)) }
            }
        }
    }

    fun <T> querySingle(sql: String, vararg params: Any, map: (ResultSet) -> T): T? =
        query(sql, *params, map = map).firstOrNull()

    /** Runs [block] while holding the lock, for read-modify-write sequences. */
    fun <T> transaction(block: () -> T): T = synchronized(lock, block)

    override fun close() = connection.close()

    private companion object {
        // Domain objects are stored as JSON next to the columns used for lookups,
        // so the schema stays small while the shared models evolve.
        val SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS classes (id TEXT PRIMARY KEY, name TEXT NOT NULL, " +
                "join_code TEXT NOT NULL UNIQUE, teacher_token TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS students (id TEXT PRIMARY KEY, class_id TEXT NOT NULL, " +
                "display_name TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS topics (id TEXT PRIMARY KEY, class_id TEXT NOT NULL, json TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS attempts (id TEXT PRIMARY KEY, student_id TEXT NOT NULL, " +
                "created_at INTEGER NOT NULL, json TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS tutor_spend (student_id TEXT PRIMARY KEY, day TEXT NOT NULL, " +
                "spent_micro_usd INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS feedback (id TEXT PRIMARY KEY, topic_id TEXT NOT NULL, " +
                "created_at INTEGER NOT NULL, json TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS tutor_messages (seq INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "attempt_id TEXT NOT NULL, created_at INTEGER NOT NULL, role TEXT NOT NULL, text TEXT NOT NULL)",
        )
    }
}
