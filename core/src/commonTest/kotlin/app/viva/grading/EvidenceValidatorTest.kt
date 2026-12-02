package app.viva.grading

import app.viva.model.AnalogyCheck
import app.viva.model.Evidence
import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Segment
import app.viva.model.Transcript
import app.viva.model.Verdict
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EvidenceValidatorTest {
    private val transcript = Transcript(
        listOf(
            Segment("s0", 0, 4_000, "So, resistance is how much a material opposes current.", lowConfidence = false),
            Segment("s1", 4_000, 9_000, "If you make the wire longer, the resistance gets", lowConfidence = false),
            Segment("s2", 9_000, 12_000, "bigger, because electrons travel further.", lowConfidence = false),
            Segment("s3", 12_000, 15_000, "A thicker wire has more resistance.", lowConfidence = true),
        ),
    )

    private fun point(verdict: Verdict, vararg evidence: Evidence) = PointResult(
        keyPointId = "k1",
        verdict = verdict,
        evidence = evidence.toList(),
        feedback = "Feedback.",
    )

    @Test
    fun normalizeRemovesCasePunctuationAndExtraSpaces() {
        assertEquals("so resistance is how much", TextNormalizer.normalize("  So,   Resistance is — how much?! "))
        assertEquals(listOf("điện", "trở", "là"), TextNormalizer.tokens("Điện trở, là..."))
    }

    @Test
    fun exactSubstringIsAccepted() {
        val evidence = Evidence("s0", "Resistance is how much a material OPPOSES current", startMs = 99_999)
        val checked = assertNotNull(EvidenceValidator.checkEvidence(evidence, transcript))
        assertEquals(0, checked.startMs)
    }

    @Test
    fun substringMustMatchWholeWords() {
        assertFalse(EvidenceValidator.quoteMatches("resist", listOf(transcript.segments[0])))
    }

    @Test
    fun eightyPercentOfTokensInOrderIsAccepted() {
        // 5 tokens, 4 of them in order in s0 ("material" replaced by "metal").
        assertTrue(EvidenceValidator.quoteMatches("how much metal opposes current", listOf(transcript.segments[0])))
    }

    @Test
    fun lessThanEightyPercentIsRejected() {
        // 5 tokens, 3 of them in order.
        assertFalse(EvidenceValidator.quoteMatches("how much copper blocks current", listOf(transcript.segments[0])))
    }

    @Test
    fun tokensOutOfOrderDoNotCount() {
        assertEquals(0.5, EvidenceValidator.tokenMatchRatio(listOf("a", "b", "c", "d"), listOf("d", "c", "a", "b")))
    }

    @Test
    fun quoteCrossingIntoTheNextSegmentIsAccepted() {
        val evidence = Evidence("s1", "the resistance gets bigger because electrons travel further")
        val checked = assertNotNull(EvidenceValidator.checkEvidence(evidence, transcript))
        assertEquals("s1", checked.segmentId)
        assertEquals(4_000, checked.startMs)
    }

    @Test
    fun quoteCrossingIntoThePreviousSegmentIsRejected() {
        assertNull(EvidenceValidator.checkEvidence(Evidence("s2", "the resistance gets bigger because"), transcript))
    }

    @Test
    fun unknownSegmentIsRejected() {
        assertNull(EvidenceValidator.checkEvidence(Evidence("s9", "resistance"), transcript))
    }

    @Test
    fun verdictWithoutSurvivingEvidenceBecomesMissing() {
        val result = EvidenceValidator.validatePoint(
            point(Verdict.COVERED, Evidence("s0", "voltage is the push that drives electrons")),
            transcript,
        )
        assertEquals(Verdict.MISSING, result.verdict)
        assertTrue(result.evidenceRejected)
        assertTrue(result.evidence.isEmpty())
    }

    @Test
    fun invalidQuotesAreDroppedWhenAnotherSurvives() {
        val result = EvidenceValidator.validatePoint(
            point(
                Verdict.PARTIAL,
                Evidence("s0", "an invented sentence nobody said"),
                Evidence("s1", "make the wire longer"),
            ),
            transcript,
        )
        assertEquals(Verdict.PARTIAL, result.verdict)
        assertFalse(result.evidenceRejected)
        assertEquals(listOf("s1"), result.evidence.map { it.segmentId })
    }

    @Test
    fun incorrectOnlyFromLowConfidenceSegmentsNeedsReview() {
        val result = EvidenceValidator.validatePoint(
            point(Verdict.INCORRECT, Evidence("s3", "a thicker wire has more resistance")),
            transcript,
        )
        assertEquals(Verdict.NEEDS_REVIEW, result.verdict)
        assertEquals(12_000, result.evidence.single().startMs)
    }

    @Test
    fun incorrectWithOneConfidentSegmentStaysIncorrect() {
        val result = EvidenceValidator.validatePoint(
            point(
                Verdict.INCORRECT,
                Evidence("s3", "a thicker wire has more resistance"),
                Evidence("s0", "resistance is how much a material opposes current"),
            ),
            transcript,
        )
        assertEquals(Verdict.INCORRECT, result.verdict)
    }

    @Test
    fun coveredFromLowConfidenceSegmentIsKept() {
        val result = EvidenceValidator.validatePoint(
            point(Verdict.COVERED, Evidence("s3", "a thicker wire has more resistance")),
            transcript,
        )
        assertEquals(Verdict.COVERED, result.verdict)
    }

    @Test
    fun missingVerdictIsNotFlaggedAsRejected() {
        val result = EvidenceValidator.validatePoint(point(Verdict.MISSING), transcript)
        assertEquals(Verdict.MISSING, result.verdict)
        assertFalse(result.evidenceRejected)
    }

    @Test
    fun validateFixesAnalogyTimesAndRecomputesScore() {
        val review = Review(
            pointResults = listOf(
                point(Verdict.COVERED, Evidence("s0", "how much a material opposes current")),
                point(Verdict.COVERED, Evidence("s0", "made-up quote that is not there")),
            ),
            analogies = listOf(
                AnalogyCheck(
                    quote = "the wire gets longer",
                    segmentId = "s1",
                    startMs = 123,
                    mappings = emptyList(),
                    breaksDownAt = null,
                    breakMatters = false,
                    revealedMisconception = null,
                ),
            ),
            summary = "",
            scorePercent = 100,
        )
        val validated = EvidenceValidator.validate(review, transcript)
        assertEquals(50, validated.scorePercent)
        assertEquals(4_000, validated.analogies.single().startMs)
    }
}
