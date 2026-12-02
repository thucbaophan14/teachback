package app.viva.teacher

import app.viva.grading.TextNormalizer
import app.viva.model.KeyPoint

/**
 * Warnings for key points that are hard to check from a transcript (SPEC 5.4). Warnings never
 * block publishing; they help the teacher write checkable claims.
 */
object KeyPointLint {
    const val VAGUE_WARNING =
        "This point may be hard to check from a spoken answer. Rewrite it as a fact the student should state."
    const val LONG_WARNING = "This point has more than 30 words. It may be two points; consider splitting it."
    const val TOO_FEW_WARNING = "A topic needs at least 3 key points."
    const val TOO_MANY_WARNING = "More than 10 key points is a lot to cover in a few minutes. Keep the most important."

    const val MAX_WORDS = 30
    const val MIN_POINTS = 3
    const val MAX_POINTS = 10

    /** Words and phrases that describe a state of mind instead of a checkable claim. */
    val VagueTerms: List<String> = listOf(
        "understand", "understands", "appreciate", "deeply", "clearly", "well", "feel", "grasp",
        "hiểu", "cảm nhận", "sâu sắc", "rõ ràng", "nắm được", "nắm vững", "thấm",
    )

    private val vagueTokens: List<List<String>> = VagueTerms.map(TextNormalizer::tokens)

    /** Warnings for one key point statement. */
    fun pointWarnings(statement: String): List<String> {
        val tokens = TextNormalizer.tokens(statement)
        return listOfNotNull(
            VAGUE_WARNING.takeIf { vagueTokens.any { phrase -> tokens.containsPhrase(phrase) } },
            LONG_WARNING.takeIf { tokens.size > MAX_WORDS },
        )
    }

    /** Warnings for the topic as a whole. */
    fun topicWarnings(keyPoints: List<KeyPoint>): List<String> = listOfNotNull(
        TOO_FEW_WARNING.takeIf { keyPoints.size < MIN_POINTS },
        TOO_MANY_WARNING.takeIf { keyPoints.size > MAX_POINTS },
    )

    /** Whole-word match: the phrase's tokens appear next to each other in this list. */
    private fun List<String>.containsPhrase(phrase: List<String>): Boolean =
        phrase.isNotEmpty() && windowed(phrase.size).any { it == phrase }
}
