package app.viva.grading

/** Text normalization used to compare quotes with transcript segments (SPEC 5.2, step 1). */
object TextNormalizer {
    private val punctuation = Regex("[\\p{P}\\p{S}]")
    private val whitespace = Regex("\\s+")

    /** Lowercase, punctuation removed, whitespace collapsed. Input is assumed to be NFC. */
    fun normalize(text: String): String = text
        .lowercase()
        .replace(punctuation, " ")
        .replace(whitespace, " ")
        .trim()

    fun tokens(text: String): List<String> = normalize(text).split(' ').filter { it.isNotEmpty() }
}
