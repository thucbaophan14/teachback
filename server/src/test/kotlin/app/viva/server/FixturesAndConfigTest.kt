package app.viva.server

import app.viva.grading.EvidenceValidator
import app.viva.model.Language
import app.viva.model.TopicStatus
import app.viva.server.ai.MockAi
import app.viva.server.storage.Repositories
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration

class FixturesAndConfigTest {
    @Test
    fun seedHasOnePublishedTopicWithHandWrittenKeyPoints() {
        val seed = Seed.load()
        val topic = seed.topics.single()
        assertEquals("Electric resistance", topic.title)
        assertEquals(TopicStatus.PUBLISHED, topic.status)
        assertEquals(listOf("k1", "k2", "k3", "k4", "k5", "k6"), topic.keyPoints.map { it.id })
        assertTrue(topic.keyPoints.all { it.commonMistakes.size <= 2 })
    }

    @Test
    fun dgnlSeedSplitsLogicAndDataAnalysisIntoSubLessonsWithOutlines() {
        val dgnl = Seed.loadAll().single { it.classroom.id == "dgnl-class" }
        assertEquals(12, dgnl.topics.size)
        assertEquals(6, dgnl.topics.count { it.title.startsWith("Logic") })
        assertEquals(6, dgnl.topics.count { it.title.startsWith("Data") })
        dgnl.topics.forEach { topic ->
            assertEquals(Language.EN, topic.language)
            assertTrue(topic.keyPoints.size in 5..8, topic.title)
            assertTrue(topic.keyPoints.all { it.commonMistakes.size <= 2 }, topic.title)
            assertTrue(topic.outline.size in 3..6, topic.title)
            assertTrue(topic.outline.all { it.prompts.isNotEmpty() && it.cues.isNotEmpty() }, topic.title)
        }
        assertEquals(dgnl.topics.size, dgnl.topics.map { it.id }.toSet().size)
    }

    @Test
    fun applyingTheSeedAgainRefreshesSeededTopicsDropsRenamedOnesAndKeepsOthers() {
        val dataDir = Files.createTempDirectory("viva-seed").toFile()
        Repositories(dataDir).use { repos ->
            val seed = Seed.load()
            val seeded = seed.topics.single()
            Seed.apply(repos, listOf(seed))
            repos.topics.save(seeded.copy(title = "Old title"))
            repos.topics.save(seeded.copy(id = "teacher-topic", title = "Teacher topic"))
            repos.topics.save(seeded.copy(id = "ptsl-1-percent-basics", title = "Renamed seed topic"))

            Seed.apply(repos, listOf(seed))

            assertEquals(seeded.title, repos.topics.byId(seeded.id)?.title)
            assertEquals("Teacher topic", repos.topics.byId("teacher-topic")?.title)
            assertNull(repos.topics.byId("ptsl-1-percent-basics"))
        }
        dataDir.deleteRecursively()
    }

    @Test
    fun mockLiveTranscriptWalksTheOutline() = runBlocking {
        val ai = MockAi(Duration.ZERO)
        val topic = Seed.load().topics.single()
        val file = File("unused.wav")
        assertEquals(topic.outline[0].cues.joinToString(" "), ai.transcribeLive(topic, file, startMs = 0))
        assertEquals(topic.outline[1].cues.joinToString(" "), ai.transcribeLive(topic, file, startMs = 25_000))
        assertEquals(topic.outline.last().cues.joinToString(" "), ai.transcribeLive(topic, file, startMs = 600_000))
        assertEquals("", ai.transcribeLive(topic.copy(outline = emptyList()), file, startMs = 0))
    }

    @Test
    fun mockFixturesParseAndSurviveValidation() = runBlocking {
        val ai = MockAi(Duration.ZERO)
        val topic = Seed.load().topics.single()
        val transcript = ai.transcribe(File("unused.wav"), Language.EN)
        val review = EvidenceValidator.validate(ai.grade(topic, transcript), transcript)
        assertEquals(58, review.scorePercent)
        assertTrue(review.pointResults.none { it.evidenceRejected })
        assertTrue(review.analogies.single().breakMatters)
        assertEquals("k6", ai.followUpQuestion(topic, review).targetKeyPointId)
    }

    @Test
    fun mockMapsFixtureOntoOtherTopicsByPosition() = runBlocking {
        val ai = MockAi(Duration.ZERO)
        val seeded = Seed.load().topics.single()
        val other = seeded.copy(keyPoints = seeded.keyPoints.take(2).mapIndexed { i, k -> k.copy(id = "x$i") })
        val transcript = ai.transcribe(File("unused.wav"), Language.EN)
        assertEquals(listOf("x0", "x1"), ai.grade(other, transcript).pointResults.map { it.keyPointId })
        assertNull(ai.followUpQuestion(other, ai.grade(other, transcript)).targetKeyPointId)
    }

    @Test
    fun configDefaultsToMockMode() {
        val config = ServerConfig.fromEnv(emptyMap())
        assertEquals(AiMode.MOCK, config.aiMode)
        assertEquals(8080, config.port)
        assertEquals("whisper-large-v3", config.whisperModel)
        assertEquals(File("./data"), config.dataDir)
    }

    @Test
    fun configReadsEnvironment() {
        val config = ServerConfig.fromEnv(
            mapOf("AI_MODE" to "LIVE", "PORT" to "9000", "DATA_DIR" to "/tmp/v", "CLAUDE_MODEL" to "m"),
        )
        assertEquals(AiMode.LIVE, config.aiMode)
        assertEquals(9000, config.port)
        assertEquals("m", config.claudeModel)
    }

    @Test
    fun configReadsTheDailyClaudeCallLimit() {
        assertNull(ServerConfig.fromEnv(emptyMap()).liveDailyClaudeCalls)
        assertEquals(150, ServerConfig.fromEnv(mapOf("LIVE_DAILY_CLAUDE_CALLS" to "150")).liveDailyClaudeCalls)
        assertFailsWith<IllegalArgumentException> { ServerConfig.fromEnv(mapOf("LIVE_DAILY_CLAUDE_CALLS" to "many")) }
    }

    @Test
    fun configReadsPricesAndTheTutorLimit() {
        val defaults = ServerConfig.fromEnv(emptyMap())
        assertNull(defaults.claudeInputUsdPerMillion)
        assertEquals(1.0, defaults.tutorDailyUsd)

        val config = ServerConfig.fromEnv(
            mapOf("CLAUDE_INPUT_USD_PER_MTOK" to "4", "CLAUDE_OUTPUT_USD_PER_MTOK" to "20", "TUTOR_DAILY_USD" to "0.5"),
        )
        assertEquals(4.0, config.claudeInputUsdPerMillion)
        assertEquals(20.0, config.claudeOutputUsdPerMillion)
        assertEquals(0.5, config.tutorDailyUsd)
        assertFailsWith<IllegalArgumentException> { ServerConfig.fromEnv(mapOf("TUTOR_DAILY_USD" to "-1")) }
    }

    @Test
    fun unknownAiModeFailsFast() {
        assertFailsWith<IllegalStateException> { ServerConfig.fromEnv(mapOf("AI_MODE" to "fake")) }
    }

    @Test
    fun liveModeListsMissingSettings() {
        assertEquals(
            listOf(
                "GROQ_API_KEY",
                "ANTHROPIC_API_KEY",
                "CLAUDE_MODEL",
                "CLAUDE_INPUT_USD_PER_MTOK",
                "CLAUDE_OUTPUT_USD_PER_MTOK",
            ),
            ServerConfig(aiMode = AiMode.LIVE).missingLiveSettings(),
        )
        val complete = ServerConfig(
            aiMode = AiMode.LIVE,
            groqApiKey = "g",
            anthropicApiKey = "k",
            claudeModel = "m",
            claudeInputUsdPerMillion = 4.0,
            claudeOutputUsdPerMillion = 20.0,
        )
        assertEquals(emptyList(), complete.missingLiveSettings())
    }
}
