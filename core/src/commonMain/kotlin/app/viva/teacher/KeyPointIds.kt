package app.viva.teacher

import app.viva.model.KeyPoint

private const val PREFIX = "k"

/** The next free id of the form `k1`, `k2`, ... for a new key point. */
fun nextKeyPointId(existing: List<KeyPoint>): String {
    val used = existing.mapNotNull { it.id.removePrefix(PREFIX).toIntOrNull() }
    return PREFIX + ((used.maxOrNull() ?: 0) + 1)
}

/**
 * Gives every key point a unique id, keeping the ids that are already unique. Blank and
 * duplicate ids get the next free `kN`. Statements and mistakes are trimmed, empty points dropped.
 */
fun List<KeyPoint>.withUniqueIds(): List<KeyPoint> {
    val kept = filter { it.statement.isNotBlank() }
    val result = mutableListOf<KeyPoint>()
    kept.forEach { point ->
        val id = point.id.trim().takeIf { it.isNotEmpty() && result.none { done -> done.id == it } }
            ?: nextKeyPointId(result + kept)
        result += point.copy(
            id = id,
            statement = point.statement.trim(),
            commonMistakes = point.commonMistakes.map(String::trim).filter(String::isNotEmpty),
        )
    }
    return result
}
