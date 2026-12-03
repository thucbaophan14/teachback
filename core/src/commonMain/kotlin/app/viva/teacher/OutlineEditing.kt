package app.viva.teacher

import app.viva.model.KeyPoint
import app.viva.model.OutlineSection

private const val OUTLINE_PREFIX = "o"

/** Separator between prompts, and between cue words, when the teacher types them on one line. */
const val OUTLINE_LIST_SEPARATOR = ";"

/** The next free id of the form `o1`, `o2`, ... for a new outline section. */
fun nextOutlineId(existing: List<OutlineSection>): String {
    val used = existing.mapNotNull { it.id.removePrefix(OUTLINE_PREFIX).toIntOrNull() }
    return OUTLINE_PREFIX + ((used.maxOrNull() ?: 0) + 1)
}

/** Splits one typed line into items: trimmed, empty items dropped. */
fun splitOutlineList(text: String): List<String> =
    text.split(OUTLINE_LIST_SEPARATOR).map(String::trim).filter(String::isNotEmpty)

/** Joins items back into the line the teacher edits. */
fun joinOutlineList(items: List<String>): String = items.joinToString("$OUTLINE_LIST_SEPARATOR ")

/**
 * The outline as it is saved: sections without a heading are dropped, text is trimmed, and blank or
 * duplicate ids get the next free `oN`.
 */
fun List<OutlineSection>.cleanedOutline(): List<OutlineSection> {
    val result = mutableListOf<OutlineSection>()
    filter { it.heading.isNotBlank() }.forEach { section ->
        val id = section.id.trim().takeIf { it.isNotEmpty() && result.none { done -> done.id == it } }
            ?: nextOutlineId(result + this)
        result += OutlineSection(
            id = id,
            heading = section.heading.trim(),
            prompts = section.prompts.map(String::trim).filter(String::isNotEmpty),
            cues = section.cues.map(String::trim).filter(String::isNotEmpty),
        )
    }
    return result
}

/** Warnings for one outline section, shown under it in the editor. */
object OutlineLint {
    const val NO_CUES_WARNING = "Add a few cue words, or the app cannot follow the student through this part."
    const val GIVES_ANSWER_WARNING =
        "A prompt repeats a key point. Students see prompts, so name the topic, not the answer."

    fun sectionWarnings(section: OutlineSection, keyPoints: List<KeyPoint>): List<String> = listOfNotNull(
        NO_CUES_WARNING.takeIf { section.heading.isNotBlank() && section.cues.none(String::isNotBlank) },
        GIVES_ANSWER_WARNING.takeIf { section.prompts.any { prompt -> keyPoints.any { it.repeatedIn(prompt) } } },
    )

    /** A prompt gives the answer away when it contains the whole key point statement. */
    private fun KeyPoint.repeatedIn(prompt: String): Boolean {
        val statement = statement.trim().trimEnd('.').lowercase()
        return statement.isNotEmpty() && statement in prompt.lowercase()
    }
}
