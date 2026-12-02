package app.viva.server

import app.viva.model.Classroom
import app.viva.model.Topic
import app.viva.model.VivaJson
import app.viva.server.storage.Repositories
import kotlinx.serialization.Serializable

/** Demo class with a hand-written topic, so the student flow works on a fresh server (SPEC 13, M1). */
@Serializable
data class SeedData(val classroom: Classroom, val teacherToken: String, val topics: List<Topic>)

object Seed {
    private const val RESOURCE = "/seed/demo_class.json"

    fun load(): SeedData {
        val text = checkNotNull(Seed::class.java.getResource(RESOURCE)) { "Missing $RESOURCE" }.readText()
        return VivaJson.decodeFromString(SeedData.serializer(), text)
    }

    /** Inserts the demo class and its topics once. Later runs leave existing data alone. */
    fun apply(repos: Repositories, seed: SeedData = load()) {
        if (repos.classes.byId(seed.classroom.id) != null) return
        repos.classes.insert(seed.classroom, seed.teacherToken)
        seed.topics.forEach(repos.topics::save)
    }
}
