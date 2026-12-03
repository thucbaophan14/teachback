package app.viva.student

import app.viva.grading.TextNormalizer
import app.viva.model.OutlineSection

/**
 * Where the student is in the topic outline while explaining.
 *
 * @property current index of the section the student is on now, or -1 when there is no outline.
 * @property reached indexes of every section the student has spoken about so far.
 * @property recentWords the last words heard, kept so a cue split across two live chunks still matches.
 */
data class OutlineProgress(val current: Int, val reached: Set<Int>, val recentWords: List<String> = emptyList()) {
    companion object {
        /** Progress at the start of a recording: the cursor is on the first section. */
        fun start(outline: List<OutlineSection>): OutlineProgress =
            if (outline.isEmpty()) OutlineProgress(current = -1, reached = emptySet()) else OutlineProgress(0, setOf(0))
    }
}

/**
 * Moves the outline cursor to the part the student is talking about, from what the live transcript
 * says. The section whose cues match the most words wins. On a tie the cursor stays where it is, or
 * moves to the nearest section ahead, because students usually follow the outline in order.
 */
object OutlineTracker {
    /** How many words are carried over to the next chunk, enough for the longest cue. */
    private const val CARRIED_WORDS = 6

    fun heard(outline: List<OutlineSection>, progress: OutlineProgress, text: String): OutlineProgress {
        val words = progress.recentWords + TextNormalizer.tokens(text)
        if (outline.isEmpty() || words.isEmpty()) return progress.copy(recentWords = words.takeLast(CARRIED_WORDS))

        val spoken = words.joinToString(" ", prefix = " ", postfix = " ")
        val scores = outline.map { section -> section.cues.count { cue -> spoken.containsCue(cue) } }
        val best = scores.max()
        val target = if (best == 0) {
            progress.current
        } else {
            val candidates = scores.indices.filter { scores[it] == best }
            nearestFrom(progress.current, candidates)
        }
        return OutlineProgress(
            current = target,
            reached = progress.reached + target,
            recentWords = words.takeLast(CARRIED_WORDS),
        )
    }

    /** The student tapped a section: the cursor moves there. Out-of-range taps change nothing. */
    fun jumpTo(outline: List<OutlineSection>, progress: OutlineProgress, index: Int): OutlineProgress =
        if (index in outline.indices) progress.copy(current = index, reached = progress.reached + index) else progress

    /** [current] itself if it is a candidate, else the first candidate after it, else the last one before it. */
    private fun nearestFrom(current: Int, candidates: List<Int>): Int = when {
        current in candidates -> current
        candidates.any { it > current } -> candidates.first { it > current }
        else -> candidates.last()
    }

    /** Whole-word match, so the cue "và" does not match inside "vào". */
    private fun String.containsCue(cue: String): Boolean {
        val normalized = TextNormalizer.normalize(cue)
        return normalized.isNotEmpty() && contains(" $normalized ")
    }
}
