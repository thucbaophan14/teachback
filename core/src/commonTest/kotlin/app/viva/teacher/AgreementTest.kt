package app.viva.teacher

import app.viva.model.Agreement
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Student
import app.viva.model.Topic
import app.viva.model.Verdict
import app.viva.model.Verdict.COVERED
import app.viva.model.Verdict.INCORRECT
import app.viva.model.Verdict.MISSING
import app.viva.model.Verdict.NEEDS_REVIEW
import app.viva.model.Verdict.PARTIAL
import app.viva.model.VerdictPair
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AgreementTest {
    private fun checked(ai: Verdict, teacher: Verdict?) =
        PointResult("k", ai, emptyList(), "", teacherOverride = teacher)

    @Test
    fun noCheckedPointMeansNoAgreement() {
        assertNull(agreement(emptyList()))
        assertNull(agreement(listOf(checked(COVERED, null), checked(MISSING, null))))
    }

    @Test
    fun pickingTheAiVerdictCountsAsAgreement() {
        val result = assertNotNull(agreement(listOf(checked(COVERED, COVERED), checked(MISSING, null))))
        assertEquals(1, result.checked)
        assertEquals(1, result.agreed)
        assertEquals(100, result.percent)
    }

    @Test
    fun pointsLeftForTheTeacherAreNotCounted() {
        assertNull(agreement(listOf(checked(NEEDS_REVIEW, COVERED))))
    }

    @Test
    fun kappaMatchesAHandComputedExample() {
        // 10 checked points: 4 covered/covered, 3 missing/missing, 2 partial→covered, 1 incorrect/incorrect.
        // Observed 0.8. AI marginals C .4 P .2 M .3 I .1, teacher C .6 P 0 M .3 I .1.
        // Expected .24 + 0 + .09 + .01 = .34, kappa = (.8 - .34) / .66.
        val results = List(4) { checked(COVERED, COVERED) } +
            List(3) { checked(MISSING, MISSING) } +
            List(2) { checked(PARTIAL, COVERED) } +
            checked(INCORRECT, INCORRECT)
        val result = assertNotNull(agreement(results))
        assertEquals(10, result.checked)
        assertEquals(8, result.agreed)
        assertEquals(80, result.percent)
        assertEquals(0.46 / 0.66, assertNotNull(result.kappa), absoluteTolerance = 1e-9)
        assertEquals(listOf(VerdictPair(PARTIAL, COVERED, 2)), result.disagreements)
        assertEquals(AgreementStrength.SUBSTANTIAL, result.strength)
    }

    @Test
    fun disagreementsAreSortedByCount() {
        val results = listOf(
            checked(MISSING, PARTIAL),
            checked(INCORRECT, COVERED),
            checked(INCORRECT, COVERED),
            checked(COVERED, COVERED),
        )
        val pairs = assertNotNull(agreement(results)).disagreements
        assertEquals(listOf(VerdictPair(INCORRECT, COVERED, 2), VerdictPair(MISSING, PARTIAL, 1)), pairs)
    }

    @Test
    fun kappaIsUndefinedWhenBothSidesUseOneVerdict() {
        val result = assertNotNull(agreement(List(3) { checked(COVERED, COVERED) }))
        assertNull(result.kappa)
        assertEquals(AgreementStrength.ALMOST_PERFECT, result.strength)
    }

    @Test
    fun strengthBands() {
        fun strength(kappa: Double) = Agreement(10, 5, kappa, emptyList()).strength
        assertEquals(AgreementStrength.POOR, strength(-0.1))
        assertEquals(AgreementStrength.SLIGHT, strength(0.2))
        assertEquals(AgreementStrength.FAIR, strength(0.4))
        assertEquals(AgreementStrength.MODERATE, strength(0.6))
        assertEquals(AgreementStrength.SUBSTANTIAL, strength(0.8))
        assertEquals(AgreementStrength.ALMOST_PERFECT, strength(0.81))
        assertNull(Agreement(2, 1, null, emptyList()).strength)
    }

    @Test
    fun formatsKappaWithTwoDecimals() {
        assertEquals("0.81", formatKappa(0.8123))
        assertEquals("0.05", formatKappa(0.049))
        assertEquals("1.00", formatKappa(1.0))
        assertEquals("-0.20", formatKappa(-0.2))
        assertEquals("0.00", formatKappa(-0.001))
    }

    @Test
    fun summaryCountsCheckedPointsOfOlderAttemptsToo() {
        val topic = Topic(
            id = "t1",
            classId = "c1",
            title = "T",
            language = Language.EN,
            sourceText = "",
            keyPoints = listOf(KeyPoint("k1", "One")),
        )
        fun attempt(id: String, createdAt: Long, ai: Verdict, teacher: Verdict?) = Attempt(
            id = id,
            topicId = "t1",
            studentId = "s1",
            durationMs = 30_000,
            status = AttemptStatus.DONE,
            review = Review(
                listOf(PointResult("k1", ai, emptyList(), "", teacherOverride = teacher)),
                emptyList(),
                "",
                0,
            ),
            createdAt = createdAt,
        )
        val summary = buildSummary(
            topic,
            listOf(attempt("a1", 1, PARTIAL, COVERED), attempt("a2", 2, COVERED, COVERED)),
            listOf(Student("s1", "c1", "An")),
        )
        val result = assertNotNull(summary.agreement)
        assertEquals(2, result.checked)
        assertEquals(1, result.agreed)
    }
}
