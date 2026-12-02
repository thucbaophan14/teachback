package app.viva.server.ai

import app.viva.model.KeyPoint
import kotlinx.serialization.Serializable

/** The model's answer to the key-point extraction prompt (SPEC 8.1). Ids are blank; the server assigns them. */
@Serializable
data class ExtractedKeyPoints(val keyPoints: List<ExtractedKeyPoint>) {
    @Serializable
    data class ExtractedKeyPoint(val statement: String, val commonMistakes: List<String> = emptyList())

    val asKeyPoints: List<KeyPoint>
        get() = keyPoints.map { KeyPoint(id = "", statement = it.statement, commonMistakes = it.commonMistakes) }
}
