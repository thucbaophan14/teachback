package app.viva.teacher

import app.viva.model.AnalogyCheck
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.Mapping
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Student
import app.viva.model.Topic
import app.viva.model.Verdict
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeyPointLintTest {
    @Test
    fun vagueEnglishWordIsFlagged() {
        assertEquals(
            listOf(KeyPointLint.VAGUE_WARNING),
            KeyPointLint.pointWarnings("The student understands why current is conserved."),
        )
    }

    @Test
    fun vietnamesePhraseIsFlaggedAsAWholePhrase() {
        assertEquals(listOf(KeyPointLint.VAGUE_WARNING), KeyPointLint.pointWarnings("Học sinh nắm vững định luật."))
        assertTrue(KeyPointLint.pointWarnings("Học sinh nắm tay bạn và nói được định luật.").isEmpty())
    }

    @Test
    fun matchIsWholeWordAndIgnoresCase() {
        assertTrue(KeyPointLint.pointWarnings("A well-insulated wire... no: wellbeing is not checked.").isNotEmpty())
        assertTrue(KeyPointLint.pointWarnings("Wellbeing and feelings are fine words.").isEmpty())
        assertTrue(KeyPointLint.pointWarnings("CLEARLY stated").isNotEmpty())
    }

    @Test
    fun checkablePointHasNoWarning() {
        assertTrue(KeyPointLint.pointWarnings("Resistance equals voltage divided by current.").isEmpty())
    }

    @Test
    fun pointOverThirtyWordsIsFlagged() {
        val long = List(31) { "word" }.joinToString(" ")
        assertEquals(listOf(KeyPointLint.LONG_WARNING), KeyPointLint.pointWarnings(long))
        assertTrue(KeyPointLint.pointWarnings(List(30) { "word" }.joinToString(" ")).isEmpty())
    }

    @Test
    fun topicNeedsThreeToTenPoints() {
        val points = { n: Int -> List(n) { KeyPoint("k$it", "point") } }
        assertEquals(listOf(KeyPointLint.TOO_FEW_WARNING), KeyPointLint.topicWarnings(points(2)))
        assertTrue(KeyPointLint.topicWarnings(points(3)).isEmpty())
        assertTrue(KeyPointLint.topicWarnings(points(10)).isEmpty())
        assertEquals(listOf(KeyPointLint.TOO_MANY_WARNING), KeyPointLint.topicWarnings(points(11)))
    }
}

class KeyPointIdsTest {
    @Test
    fun nextIdFollowsTheHighestNumber() {
        assertEquals("k1", nextKeyPointId(emptyList()))
        assertEquals("k8", nextKeyPointId(listOf(KeyPoint("k2", "a"), KeyPoint("k7", "b"), KeyPoint("x", "c"))))
    }

    @Test
    fun blankAndDuplicateIdsAreReplacedAndEmptyPointsDropped() {
        val fixed = listOf(
            KeyPoint("k1", " First "),
            KeyPoint("", "Second", listOf(" mistake ", " ")),
            KeyPoint("k1", "Third"),
            KeyPoint("k9", "   "),
        ).withUniqueIds()
        assertEquals(listOf("k1", "k2", "k3"), fixed.map { it.id })
        assertEquals("First", fixed[0].statement)
        assertEquals(listOf("mistake"), fixed[1].commonMistakes)
    }
}

class ClassSummaryTest {
    private val topic = Topic(
        id = "t1",
        classId = "c1",
        title = "Resistance",
        language = Language.EN,
        sourceText = "",
        keyPoints = listOf(KeyPoint("k1", "a"), KeyPoint("k2", "b")),
    )
    private val students = listOf(Student("s1", "c1", "Bao"), Student("s2", "c1", "An"))

    /** A graded attempt with the verdicts for k1 and k2. */
    private fun attempt(
        id: String,
        student: String,
        createdAt: Long,
        verdicts: Pair<Verdict, Verdict>,
        misconception: String? = null,
    ): Attempt {
        val results = listOf(
            PointResult("k1", verdicts.first, emptyList(), "k1 feedback"),
            PointResult("k2", verdicts.second, emptyList(), "Current is not used up."),
        )
        val analogies = misconception?.let {
            listOf(AnalogyCheck("q", "s0", 0, emptyList(), null, breakMatters = true, revealedMisconception = it))
        }.orEmpty()
        return Attempt(
            id = id,
            topicId = "t1",
            studentId = student,
            durationMs = 30_000,
            status = AttemptStatus.DONE,
            review = Review(results, analogies, "", scorePercent = app.viva.grading.Score.percent(results)),
            createdAt = createdAt,
        )
    }

    @Test
    fun usesTheLatestGradedAttemptPerStudent() {
        val summary = buildSummary(
            topic,
            listOf(
                attempt("a1", "s1", 1, Verdict.MISSING to Verdict.MISSING),
                attempt("a2", "s1", 2, Verdict.COVERED to Verdict.INCORRECT),
                attempt("a3", "s1", 3, Verdict.MISSING to Verdict.MISSING).copy(status = AttemptStatus.FAILED),
                attempt("a4", "s2", 1, Verdict.PARTIAL to Verdict.INCORRECT),
            ),
            students,
        )
        assertEquals(3, summary.attemptCount)
        assertEquals(listOf("An", "Bao"), summary.matrix.map { it.displayName })
        assertEquals("a2", summary.matrix.last().attemptId)
        assertEquals(Verdict.INCORRECT, summary.matrix.last().verdicts["k2"])
        val k2 = summary.pointStats.single { it.keyPointId == "k2" }
        assertEquals(2, k2.incorrect)
        assertEquals(2, k2.missed)
        // Latest scores: Bao 50 (covered + incorrect), An 25 (partial + incorrect).
        assertEquals(38, summary.averageScore)
    }

    @Test
    fun misconceptionsAreGroupedByTextAndSorted() {
        val summary = buildSummary(
            topic,
            listOf(
                attempt("a1", "s1", 1, Verdict.COVERED to Verdict.INCORRECT, misconception = "Current is used up."),
                attempt("a2", "s2", 1, Verdict.COVERED to Verdict.COVERED, misconception = "Current is used up."),
            ),
            students,
        )
        val top = summary.misconceptions.first()
        assertEquals("Current is used up.", top.text)
        assertEquals(2, top.count)
        assertEquals(listOf(2, 1), summary.misconceptions.map { it.count })
    }

    @Test
    fun similarMisconceptionsAreGroupedAndEachAttemptCountsOnce() {
        val summary = buildSummary(
            topic,
            listOf(
                attempt("a1", "s1", 1, Verdict.COVERED to Verdict.COVERED, misconception = "Current is used up."),
                attempt(
                    "a2",
                    "s2",
                    1,
                    Verdict.COVERED to Verdict.INCORRECT,
                    misconception = "The current gets used up.",
                ),
            ),
            students,
        )
        // The INCORRECT feedback of k2 in a2 ("Current is not used up.") is negated, so it stays apart.
        val top = summary.misconceptions.first()
        assertEquals("Current is used up.", top.text)
        assertEquals(2, top.count)
        assertEquals(listOf("The current gets used up."), top.otherWordings)
        assertEquals(listOf(2, 1), summary.misconceptions.map { it.count })
    }

    @Test
    fun analogiesOfTheLatestAttemptsComeWithTheStudentAndHoldingOnesFirst() {
        val summary = buildSummary(
            topic,
            listOf(
                attempt("a1", "s1", 1, Verdict.COVERED to Verdict.COVERED, misconception = "Old try."),
                attempt("a2", "s1", 2, Verdict.COVERED to Verdict.COVERED, misconception = "Current is used up."),
                attempt("a3", "s2", 1, Verdict.COVERED to Verdict.COVERED).let { attempt ->
                    val water = AnalogyCheck(
                        "like water in a pipe",
                        "s1",
                        0,
                        listOf(Mapping("pipe", "wire", correct = true)),
                        breaksDownAt = "Water can leak.",
                        breakMatters = false,
                        revealedMisconception = null,
                    )
                    attempt.copy(review = attempt.review?.copy(analogies = listOf(water)))
                },
            ),
            students,
        )
        assertEquals(listOf("a3", "a2"), summary.analogies.map { it.attemptId })
        assertEquals(listOf("An", "Bao"), summary.analogies.map { it.displayName })
        assertEquals(listOf(true, false), summary.analogies.map { it.analogy.holdsUp })
    }

    @Test
    fun anAnalogyWithAWrongMappingDoesNotHoldUp() {
        val analogy = AnalogyCheck("q", "s0", 0, listOf(Mapping("dam", "resistor", correct = false)), null, false, null)
        assertFalse(analogy.holdsUp)
        assertTrue(analogy.copy(mappings = emptyList()).holdsUp)
        assertFalse(analogy.copy(mappings = emptyList(), revealedMisconception = "Heat is temperature.").holdsUp)
    }

    @Test
    fun mostMissedSkipsPointsNobodyMissed() {
        val summary = buildSummary(topic, listOf(attempt("a1", "s1", 1, Verdict.COVERED to Verdict.MISSING)), students)
        assertEquals(listOf("k2"), summary.mostMissed().map { it.keyPointId })
    }

    @Test
    fun emptyClassHasNoAverage() {
        val summary = buildSummary(topic, emptyList(), students)
        assertNull(summary.averageScore)
        assertTrue(summary.matrix.isEmpty())
        assertNull(summary.pointStats.first().creditShare())
    }

    @Test
    fun creditShareUsesTheScoreRules() {
        val summary = buildSummary(
            topic,
            listOf(
                attempt("a1", "s1", 1, Verdict.COVERED to Verdict.MISSING),
                attempt("a2", "s2", 1, Verdict.PARTIAL to Verdict.MISSING),
            ),
            students,
        )
        assertEquals(0.75, summary.pointStats.first().creditShare())
    }
}

class OverridesTest {
    private val attempt = Attempt(
        id = "a1",
        topicId = "t1",
        studentId = "s1",
        durationMs = 30_000,
        status = AttemptStatus.DONE,
        review = Review(
            listOf(
                PointResult("k1", Verdict.COVERED, emptyList(), ""),
                PointResult("k2", Verdict.MISSING, emptyList(), ""),
            ),
            emptyList(),
            "",
            scorePercent = 50,
        ),
        createdAt = 0,
    )

    @Test
    fun overrideChangesTheScore() {
        val changed = attempt.withOverride("k2", Verdict.COVERED, "  Said it in the follow-up. ")
        val point = changed?.review?.pointResults?.last()
        assertEquals(Verdict.COVERED, point?.teacherOverride)
        assertEquals("Said it in the follow-up.", point?.teacherNote)
        assertEquals(100, changed?.review?.scorePercent)
    }

    @Test
    fun nullVerdictRemovesTheOverride() {
        val back = attempt.withOverride("k2", Verdict.COVERED, null)?.withOverride("k2", null, "")
        assertNull(back?.review?.pointResults?.last()?.teacherOverride)
        assertNull(back?.review?.pointResults?.last()?.teacherNote)
        assertEquals(50, back?.review?.scorePercent)
    }

    @Test
    fun unknownPointOrMissingReviewGivesNull() {
        assertNull(attempt.withOverride("k9", Verdict.COVERED, null))
        assertNull(attempt.copy(review = null).withOverride("k1", Verdict.COVERED, null))
    }
}
