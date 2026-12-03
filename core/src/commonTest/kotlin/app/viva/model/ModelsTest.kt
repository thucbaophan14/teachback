package app.viva.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModelsTest {
    private val topic = Topic(
        id = "t1",
        classId = "c1",
        title = "Electric resistance",
        language = Language.EN,
        sourceText = "Secret notes",
        keyPoints = listOf(KeyPoint("k1", "Resistance opposes current.")),
    )

    @Test
    fun topicForStudentHidesKeyPointsAndSource() {
        val forStudent = topic.forStudent()
        assertEquals(
            TopicForStudent("t1", "Electric resistance", Language.EN, 240, 180, TopicMode.STUDENT_CHOOSES),
            forStudent,
        )
        val json = VivaJson.encodeToString(TopicForStudent.serializer(), forStudent)
        assertFalse("keyPoints" in json)
        assertFalse("Secret" in json)
    }

    @Test
    fun topicForStudentKeepsTheOutline() {
        val outline = listOf(OutlineSection("o1", "Definition", prompts = listOf("Say what it does")))
        assertEquals(outline, topic.copy(outline = outline).forStudent().outline)
    }

    @Test
    fun topicWithoutOutlineParses() {
        val json = VivaJson.encodeToString(Topic.serializer(), topic).replace(",\"outline\":[]", "")
        assertEquals(emptyList(), VivaJson.decodeFromString(Topic.serializer(), json).outline)
    }

    @Test
    fun transcriptTextBetweenTakesSegmentsStartingInTheWindow() {
        val transcript = Transcript(
            listOf(
                Segment("s0", 0, 5_000, "a", false),
                Segment("s1", 5_000, 9_000, "b", false),
                Segment("s2", 9_000, 12_000, "c", false),
            ),
        )
        assertEquals("b c", transcript.textBetween(4_000, 10_000))
        assertEquals("", transcript.textBetween(13_000, 20_000))
    }

    @Test
    fun effectiveVerdictPrefersTeacherOverride() {
        val result = PointResult("k1", Verdict.INCORRECT, emptyList(), "", teacherOverride = Verdict.COVERED)
        assertEquals(Verdict.COVERED, result.effectiveVerdict)
        assertEquals(Verdict.INCORRECT, result.copy(teacherOverride = null).effectiveVerdict)
    }

    @Test
    fun finishedStatuses() {
        assertTrue(AttemptStatus.DONE.isFinished)
        assertTrue(AttemptStatus.FAILED.isFinished)
        assertFalse(AttemptStatus.GRADING.isFinished)
    }

    @Test
    fun transcriptLooksUpSegmentsAndNeighbours() {
        val transcript = Transcript(listOf(Segment("s0", 0, 1, "a", false), Segment("s1", 1, 2, "b", false)))
        assertEquals("b", transcript.nextSegment("s0")?.text)
        assertNull(transcript.nextSegment("s1"))
        assertNull(transcript.nextSegment("s7"))
        assertNull(transcript.segment("s7"))
    }

    @Test
    fun aiResponseWithoutTimesOrScoreParses() {
        // Shape of the grading response (SPEC 8.2): no startMs, no scorePercent, extra keys.
        val json = """
            {"pointResults":[{"keyPointId":"k1","verdict":"PARTIAL",
              "evidence":[{"segmentId":"s0","quote":"it opposes"}],"feedback":"Say what it opposes."}],
             "analogies":[],"summary":"Short.","confidence":"high"}
        """.trimIndent()
        val review = VivaJson.decodeFromString(Review.serializer(), json)
        assertEquals(Verdict.PARTIAL, review.pointResults.single().verdict)
        assertEquals(0, review.pointResults.single().evidence.single().startMs)
        assertEquals(0, review.scorePercent)
    }

    @Test
    fun attemptRoundTrips() {
        val attempt = Attempt("a1", "t1", "st1", 30_000, AttemptStatus.DONE, createdAt = 1L)
        val json = VivaJson.encodeToString(Attempt.serializer(), attempt)
        assertEquals(attempt, VivaJson.decodeFromString(Attempt.serializer(), json))
    }
}
