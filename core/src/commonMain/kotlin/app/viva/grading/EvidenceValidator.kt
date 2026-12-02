package app.viva.grading

import app.viva.model.Evidence
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Segment
import app.viva.model.Transcript
import app.viva.model.Verdict

/**
 * Protection against invented quotes (SPEC 5.2). Runs after every grading call, before saving.
 *
 * A quote is accepted when its segment exists and the normalized quote is a substring of the
 * normalized segment text, or when at least [MIN_TOKEN_MATCH] of the quote's tokens appear in
 * order in the segment, or in the segment followed by its next neighbour.
 */
object EvidenceValidator {
    const val MIN_TOKEN_MATCH = 0.8

    private val verdictsNeedingEvidence = setOf(Verdict.COVERED, Verdict.PARTIAL, Verdict.INCORRECT)

    /** Validates every point result and analogy of [review], then recomputes the score. */
    fun validate(review: Review, transcript: Transcript): Review = review.copy(
        pointResults = review.pointResults.map { validatePoint(it, transcript) },
        analogies = review.analogies.map { analogy ->
            val segment = transcript.segment(analogy.segmentId)
            if (segment != null) analogy.copy(startMs = segment.startMs) else analogy
        },
    ).withComputedScore()

    fun validatePoint(result: PointResult, transcript: Transcript): PointResult {
        val surviving = result.evidence.mapNotNull { checkEvidence(it, transcript) }
        val onlyLowConfidence = surviving.all { transcript.segment(it.segmentId)?.lowConfidence == true }
        return when {
            result.verdict !in verdictsNeedingEvidence -> result.copy(evidence = surviving)

            surviving.isEmpty() -> result.copy(
                verdict = Verdict.MISSING,
                evidence = emptyList(),
                evidenceRejected = true,
            )

            result.verdict == Verdict.INCORRECT && onlyLowConfidence -> result.copy(
                verdict = Verdict.NEEDS_REVIEW,
                evidence = surviving,
            )

            else -> result.copy(evidence = surviving)
        }
    }

    /** Returns the evidence with the segment's real start time, or `null` when the quote is rejected. */
    fun checkEvidence(evidence: Evidence, transcript: Transcript): Evidence? {
        val segment = transcript.segment(evidence.segmentId) ?: return null
        val withNeighbour = listOfNotNull(segment, transcript.nextSegment(segment.id))
        val accepted = quoteMatches(evidence.quote, listOf(segment)) || quoteMatches(evidence.quote, withNeighbour)
        return if (accepted) evidence.copy(startMs = segment.startMs) else null
    }

    fun quoteMatches(quote: String, segments: List<Segment>): Boolean {
        val normalizedQuote = TextNormalizer.normalize(quote)
        val text = segments.joinToString(" ") { it.text }
        // Padding with spaces makes the substring check match whole words only.
        val isSubstring = " ${TextNormalizer.normalize(text)} ".contains(" $normalizedQuote ")
        return normalizedQuote.isNotEmpty() &&
            (
                isSubstring ||
                    tokenMatchRatio(TextNormalizer.tokens(quote), TextNormalizer.tokens(text)) >= MIN_TOKEN_MATCH
                )
    }

    /** Share of [quote] tokens that appear in order in [text] (longest common subsequence). */
    fun tokenMatchRatio(quote: List<String>, text: List<String>): Double {
        if (quote.isEmpty()) return 0.0
        return longestCommonSubsequence(quote, text).toDouble() / quote.size
    }

    private fun longestCommonSubsequence(a: List<String>, b: List<String>): Int {
        var previous = IntArray(b.size + 1)
        for (i in a.indices) {
            val current = IntArray(b.size + 1)
            for (j in b.indices) {
                current[j + 1] = if (a[i] == b[j]) previous[j] + 1 else maxOf(previous[j + 1], current[j])
            }
            previous = current
        }
        return previous[b.size]
    }
}
