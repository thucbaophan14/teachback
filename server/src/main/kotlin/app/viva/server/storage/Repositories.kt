package app.viva.server.storage

import java.io.File

/** All server storage, created once per application. */
class Repositories(dataDir: File) : AutoCloseable {
    private val db = Database(dataDir)
    val classes = ClassRepository(db)
    val topics = TopicRepository(db)
    val attempts = AttemptRepository(db, audioDir = File(dataDir, "audio"))
    val tutorSpend = TutorSpendRepository(db)
    val tutorLog = TutorLogRepository(db)
    val feedback = FeedbackRepository(db, audioDir = File(dataDir, "feedback"))

    override fun close() = db.close()
}
