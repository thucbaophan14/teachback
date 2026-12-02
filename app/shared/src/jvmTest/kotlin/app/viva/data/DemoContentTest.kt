package app.viva.data

import app.viva.demo.DemoTopic
import app.viva.model.Language
import app.viva.model.Verdict
import app.viva.model.VivaJson
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Checks the bundled demo files (SPEC 10). Runs on the JVM, where tests can read the resource folder. */
class DemoContentTest {
    private val topics: List<DemoTopic> = DemoTopicFiles.map { name ->
        val file = File("src/commonMain/composeResources/files/demo/$name.json")
        VivaJson.decodeFromString(DemoTopic.serializer(), file.readText())
    }

    @Test
    fun twoEnglishTopicsAndOneVietnamese() {
        assertEquals(listOf(Language.EN, Language.EN, Language.VI), topics.map { it.topic.language })
    }

    @Test
    fun everyQuoteIsFoundInTheTranscript() {
        topics.forEach { demo ->
            val rejected = demo.preparedReview().pointResults.filter { it.evidenceRejected }
            assertTrue(rejected.isEmpty(), "${demo.topic.title}: rejected ${rejected.map { it.keyPointId }}")
        }
    }

    @Test
    fun everyKeyPointHasAResultAndNoneNeedsReview() {
        topics.forEach { demo ->
            val review = demo.preparedReview()
            assertEquals(demo.topic.keyPoints.map { it.id }, review.pointResults.map { it.keyPointId })
            assertTrue(review.pointResults.none { it.verdict == Verdict.NEEDS_REVIEW }, demo.topic.title)
        }
    }

    @Test
    fun scoresComeFromSharedCode() {
        assertEquals(listOf(58, 67, 50), topics.map { it.preparedReview().scorePercent })
    }

    @Test
    fun everyResultShowsABrokenAnalogyAndAFollowUp() {
        topics.forEach { demo ->
            assertTrue(demo.review.analogies.any { analogy -> analogy.mappings.any { !it.correct } }, demo.topic.title)
            val target = demo.followUp.targetKeyPointId
            assertTrue(target == null || demo.topic.keyPoints.any { it.id == target }, demo.topic.title)
        }
    }

    @Test
    fun appLoadsTheSameFilesThroughComposeResources() = runTest {
        assertEquals(topics, loadDemoTopics())
    }
}
