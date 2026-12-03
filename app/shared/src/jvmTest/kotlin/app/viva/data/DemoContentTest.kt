package app.viva.data

import app.viva.demo.DemoTopic
import app.viva.model.Language
import app.viva.model.Verdict
import app.viva.model.VivaJson
import app.viva.student.OutlineProgress
import app.viva.student.OutlineTracker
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
    fun twoEnglishTopicsAndThreeVietnamese() {
        assertEquals(
            listOf(Language.EN, Language.EN, Language.VI, Language.VI, Language.VI),
            topics.map { it.topic.language },
        )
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
        assertEquals(listOf(58, 67, 50, 75, 67), topics.map { it.preparedReview().scorePercent })
    }

    /** Fed to the tracker in 4-second chunks, as the recording screen does, the transcript walks the outline. */
    @Test
    fun preparedTranscriptMovesTheOutlineCursor() {
        topics.forEach { demo ->
            val outline = demo.topic.outline
            assertTrue(outline.isNotEmpty(), demo.topic.title)
            val end = demo.transcript.segments.last().endMs
            val progress = (0 until end step CHUNK_MS).fold(OutlineProgress.start(outline)) { progress, from ->
                OutlineTracker.heard(outline, progress, demo.transcript.textBetween(from, from + CHUNK_MS))
            }
            val minimum = if (demo.topic.language == Language.VI) outline.size else outline.size - 1
            assertTrue(progress.reached.size >= minimum, "${demo.topic.title}: reached ${progress.reached}")
        }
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

    private companion object {
        const val CHUNK_MS = 4_000L
    }
}
