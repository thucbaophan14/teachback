package app.viva.server.storage

import java.io.File

/** All server storage, created once per application. */
class Repositories(dataDir: File) : AutoCloseable {
    private val db = Database(dataDir)
    val classes = ClassRepository(db)
    val topics = TopicRepository(db)
    val attempts = AttemptRepository(db, audioDir = File(dataDir, "audio"))

    override fun close() = db.close()
}
