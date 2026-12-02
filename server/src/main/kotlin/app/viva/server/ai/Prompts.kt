package app.viva.server.ai

import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.Transcript
import app.viva.model.VivaJson
import app.viva.playback.formatMs
import kotlinx.serialization.json.JsonElement

/** Prompt templates and response schemas stored in `resources/prompts` (SPEC 8). */
object Prompts {
    private val Placeholder = Regex("""\{(\w+)}""")

    fun template(name: String): String = resource("$name.txt")

    fun schema(name: String): JsonElement = VivaJson.parseToJsonElement(resource("$name.schema.json"))

    /**
     * Replaces `{name}` placeholders in one pass. Unknown placeholders stay as they are, so JSON
     * examples in a template and braces inside inserted values are left alone.
     */
    fun render(template: String, values: Map<String, String>): String =
        Placeholder.replace(template) { match -> values[match.groupValues[1]] ?: match.value }

    private fun resource(file: String): String =
        checkNotNull(Prompts::class.java.getResource("/prompts/$file")) { "Missing prompt resource $file" }.readText()
}

/** The language name used inside prompts. */
fun Language.promptName(): String = when (this) {
    Language.EN -> "English"
    Language.VI -> "Vietnamese"
}

/** Lines like `[k1] statement | common mistakes: a; b` (SPEC 8.2). */
fun formatKeyPoints(keyPoints: List<KeyPoint>): String = keyPoints.joinToString("\n") { point ->
    val mistakes = if (point.commonMistakes.isEmpty()) {
        ""
    } else {
        " | common mistakes: ${point.commonMistakes.joinToString(
            "; ",
        )}"
    }
    "[${point.id}] ${point.statement}$mistakes"
}

/** Lines like `[s3 01:12-01:20] text`, with ` [low-confidence]` when flagged (SPEC 8.2). */
fun formatSegments(transcript: Transcript): String = transcript.segments.joinToString("\n") { segment ->
    val flag = if (segment.lowConfidence) " [low-confidence]" else ""
    "[${segment.id} ${formatMs(segment.startMs)}-${formatMs(segment.endMs)}] ${segment.text}$flag"
}
