package app.viva.server

import app.viva.model.Classroom
import app.viva.model.Topic
import app.viva.model.VivaJson
import app.viva.server.storage.Repositories
import kotlinx.serialization.Serializable

/** A demo class with hand-written topics, so the student flow works on a fresh server (SPEC 13, M1). */
@Serializable
data class SeedData(val classroom: Classroom, val teacherToken: String, val topics: List<Topic>)

object Seed {
    /** The physics class the mock fixtures are written for. */
    private const val PHYSICS = "/seed/demo_class.json"

    /** Logic and data analysis sub-lessons, with outlines. */
    private const val DGNL = "/seed/dgnl_class.json"

    /** Ids of seeded topics that a later seed renamed. They are deleted so old databases match the seed. */
    private val retiredTopicIds = listOf(
        "ptsl-1-percent-basics",
        "ptsl-2-percent-terms",
        "ptsl-3-weighted-average",
        "ptsl-4-mixing",
        "ptsl-5-shift-assumption",
        "ptsl-6-workflow",
    )

    fun load(resource: String = PHYSICS): SeedData {
        val text = checkNotNull(Seed::class.java.getResource(resource)) { "Missing $resource" }.readText()
        return VivaJson.decodeFromString(SeedData.serializer(), text)
    }

    fun loadAll(): List<SeedData> = listOf(PHYSICS, DGNL).map(::load)

    /**
     * Inserts each demo class once and rewrites its seeded topics on every start, so a server with an
     * old database picks up edited seed content. Renamed seed topics are deleted. Students, attempts
     * and teacher-made topics are kept.
     */
    fun apply(repos: Repositories, seeds: List<SeedData> = loadAll()) {
        retiredTopicIds.forEach(repos.topics::delete)
        seeds.forEach { seed ->
            if (repos.classes.byId(seed.classroom.id) == null) {
                repos.classes.insert(seed.classroom, seed.teacherToken)
            }
            seed.topics.forEach(repos.topics::save)
        }
    }
}
