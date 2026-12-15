package app.viva.server.ai

import app.viva.model.FollowUp
import app.viva.model.FollowUpGrade
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.Review
import app.viva.model.Topic
import app.viva.model.Transcript
import app.viva.model.VivaJson
import kotlinx.coroutines.delay
import kotlinx.serialization.KSerializer
import java.io.File
import kotlin.time.Duration

/**
 * Mock AI (SPEC 8.5): returns fixtures, including suggested key points, after [stepDelay], whatever the audio says.
 * The fixture review is written for the seeded "Electric resistance" topic. For other topics,
 * its point results are mapped onto the topic's key points by position.
 */
class MockAi(private val stepDelay: Duration) :
    Transcriber,
    Grader,
    LiveTranscriber,
    Tutor {
    private val transcript = fixture("transcript.json", Transcript.serializer())
    private val review = fixture("review.json", Review.serializer())
    private val followUp = fixture("follow_up.json", FollowUp.serializer())
    private val followUpGrade = fixture("follow_up_grade.json", FollowUpGrade.serializer())
    private val keyPoints = fixture("key_points.json", ExtractedKeyPoints.serializer())

    override suspend fun transcribe(audio: File, language: Language): Transcript {
        delay(stepDelay)
        return transcript
    }

    /**
     * Pretends the student follows the outline at one part per [MOCK_SECTION_MS]: returns the cues of
     * the part that matches [startMs], so the cursor moves without a speech-to-text provider.
     */
    override suspend fun transcribeLive(topic: Topic, audio: File, startMs: Long): String {
        if (topic.outline.isEmpty()) return ""
        val index = (startMs / MOCK_SECTION_MS).toInt().coerceAtMost(topic.outline.lastIndex)
        return topic.outline[index].cues.joinToString(" ")
    }

    override suspend fun grade(topic: Topic, transcript: Transcript): Review {
        delay(stepDelay)
        val results = topic.keyPoints.zip(review.pointResults) { keyPoint, result ->
            result.copy(keyPointId = keyPoint.id)
        }
        return review.copy(pointResults = results)
    }

    override suspend fun followUpQuestion(topic: Topic, review: Review): FollowUp {
        val target = followUp.targetKeyPointId
        return if (target == null || topic.keyPoints.any { it.id == target }) {
            followUp
        } else {
            followUp.copy(targetKeyPointId = null)
        }
    }

    override suspend fun gradeFollowUp(
        topic: Topic,
        question: String,
        target: String,
        answer: Transcript,
    ): FollowUpGrade {
        delay(stepDelay)
        return followUpGrade
    }

    override suspend fun extractKeyPoints(sourceText: String, language: Language): List<KeyPoint> {
        delay(stepDelay)
        return keyPoints.asKeyPoints
    }

    /** A fixed answer that costs nothing, so the whole flow works without keys. */
    override suspend fun answer(prompt: TutorPrompt): TutorAnswer = TutorAnswer(
        text = "Mock mode: with AI_MODE=live, the tutor would answer your question about " +
            "\"${prompt.topicTitle}\" here.",
        inputTokens = 0,
        outputTokens = 0,
    )

    private companion object {
        const val MOCK_SECTION_MS = 20_000L
    }

    private fun <T> fixture(name: String, serializer: KSerializer<T>): T {
        val text = checkNotNull(javaClass.getResource("/fixtures/$name")) { "Missing fixture $name" }.readText()
        return VivaJson.decodeFromString(serializer, text)
    }
}
