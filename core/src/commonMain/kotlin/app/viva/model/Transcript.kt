package app.viva.model

import kotlinx.serialization.Serializable

@Serializable
data class Segment(
    /** "s0", "s1", ... */
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val lowConfidence: Boolean,
)

@Serializable
data class Transcript(val segments: List<Segment>) {
    fun segment(id: String): Segment? = segments.firstOrNull { it.id == id }

    /** The segment that follows [id] in speaking order, if any. */
    fun nextSegment(id: String): Segment? {
        val index = segments.indexOfFirst { it.id == id }
        return if (index >= 0) segments.getOrNull(index + 1) else null
    }

    /** Text of the segments that start in [fromMs, toMs), joined with spaces. */
    fun textBetween(fromMs: Long, toMs: Long): String =
        segments.filter { it.startMs in fromMs until toMs }.joinToString(" ") { it.text }
}
