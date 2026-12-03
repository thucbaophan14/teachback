package app.viva.teacher

import app.viva.grading.TextNormalizer

/** One group of texts that say about the same thing, with the wording used most often first. */
data class TextGroup<T>(val wordings: List<String>, val items: List<T>)

/**
 * Groups texts that say about the same thing in different words (SPEC 5.3). Two texts are similar when
 * the Jaccard similarity of their content words is at least [threshold] and both or neither are negated,
 * so "current is used up" never joins "current is not used up". Content words are the normalized
 * tokens without common function words, with simple English endings removed ("uses", "used" → "us").
 *
 * Wordings are compared with the most frequent wording of each group, most frequent first, so the result
 * does not depend on the order of [entries]. Groups are sorted by size, largest first.
 */
fun <T> groupSimilarTexts(entries: List<Pair<String, T>>, threshold: Double = SIMILAR_THRESHOLD): List<TextGroup<T>> {
    val byWording = entries.groupBy({ it.first.trim() }, { it.second }).filterKeys { it.isNotEmpty() }
    val wordings = byWording.keys.sortedWith(compareByDescending<String> { byWording.getValue(it).size }.thenBy { it })
    val groups = mutableListOf<MutableList<String>>()
    val heads = mutableListOf<Set<String>>()
    for (wording in wordings) {
        val words = contentWords(wording)
        val index = heads.indexOfFirst { it.isNegated() == words.isNegated() && jaccard(it, words) >= threshold }
        if (index >= 0) {
            groups[index] += wording
        } else {
            groups += mutableListOf(wording)
            heads += words
        }
    }
    return groups
        .map { group -> TextGroup(group, group.flatMap { byWording.getValue(it) }) }
        .sortedByDescending { it.items.size }
}

/** Normalized words without function words, with simple English endings removed. */
fun contentWords(text: String): Set<String> =
    TextNormalizer.tokens(text).filterNot { it in StopWords }.map(::stem).toSet()

private fun stem(word: String): String {
    val stemmable = word.length >= MIN_STEM_INPUT && word.all { it in 'a'..'z' }
    val suffix = EnglishSuffixes.firstOrNull { word.endsWith(it) && word.length - it.length >= MIN_STEM }
    return if (stemmable && suffix != null) word.dropLast(suffix.length) else word
}

private fun Set<String>.isNegated(): Boolean = any { it in Negations }

private fun jaccard(a: Set<String>, b: Set<String>): Double {
    if (a.isEmpty() && b.isEmpty()) return 1.0
    return (a intersect b).size.toDouble() / (a union b).size
}

/** "isn't" is normalized to "isn t", so the first half marks the negation. */
private val Negations = setOf(
    "not", "no", "never", "cannot", "isn", "aren", "doesn", "don", "didn", "wasn", "weren", "won",
    "không", "chẳng", "chưa",
)

private val EnglishSuffixes = listOf("ing", "ed", "es", "s")

private val StopWords = setOf(
    // English
    "a", "an", "the", "is", "are", "was", "were", "be", "been", "of", "to", "in", "on", "at", "for", "and", "or",
    "that", "this", "it", "its", "as", "by", "with", "you", "your", "they", "their", "student", "students",
    "said", "says", "say", "think", "thinks", "thought", "believe", "believes", "means",
    // Vietnamese
    "là", "của", "và", "thì", "mà", "có", "được", "một", "các", "những", "cho", "khi", "bạn", "em", "nói",
    "rằng", "nghĩ",
)

const val SIMILAR_THRESHOLD = 0.5
private const val MIN_STEM_INPUT = 4
private const val MIN_STEM = 2
