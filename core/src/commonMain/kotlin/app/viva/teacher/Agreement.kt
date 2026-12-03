package app.viva.teacher

import app.viva.model.Agreement
import app.viva.model.PointResult
import app.viva.model.Verdict
import app.viva.model.VerdictPair
import kotlin.math.abs
import kotlin.math.roundToInt

/** The verdicts both the AI and the teacher can give; NEEDS_REVIEW is a request for a check, not a verdict. */
private val GradedVerdicts = listOf(Verdict.COVERED, Verdict.PARTIAL, Verdict.MISSING, Verdict.INCORRECT)

/**
 * Compares the AI verdict with the teacher's verdict on every point the teacher checked (SPEC 5.6).
 * A point counts as checked when the teacher picked a verdict, the same as the AI's or not.
 * Points the AI left for the teacher (NEEDS_REVIEW) are not counted.
 * Returns `null` when no point was checked.
 */
fun agreement(results: List<PointResult>): Agreement? {
    val pairs = results.mapNotNull { result ->
        val teacher = result.teacherOverride?.takeIf { it in GradedVerdicts }
        if (teacher != null && result.verdict in GradedVerdicts) result.verdict to teacher else null
    }
    if (pairs.isEmpty()) return null
    val total = pairs.size.toDouble()
    val agreed = pairs.count { (ai, teacher) -> ai == teacher }
    val observed = agreed / total
    val expected = GradedVerdicts.sumOf { verdict ->
        pairs.count { it.first == verdict } / total * (pairs.count { it.second == verdict } / total)
    }
    return Agreement(
        checked = pairs.size,
        agreed = agreed,
        kappa = if (expected >= 1.0) null else (observed - expected) / (1.0 - expected),
        disagreements = pairs
            .filter { (ai, teacher) -> ai != teacher }
            .groupingBy { it }
            .eachCount()
            .map { (pair, count) -> VerdictPair(pair.first, pair.second, count) }
            .sortedWith(compareByDescending<VerdictPair> { it.count }.thenBy { it.ai }.thenBy { it.teacher }),
    )
}

/** Share of checked points where the AI and the teacher agree, 0..100. */
val Agreement.percent: Int get() = (PERCENT * agreed.toDouble() / checked).roundToInt()

/** Landis and Koch bands for Cohen's kappa, so a teacher can read the number. */
enum class AgreementStrength { POOR, SLIGHT, FAIR, MODERATE, SUBSTANTIAL, ALMOST_PERFECT }

/** The band for [Agreement.kappa]; an undefined kappa with full agreement is ALMOST_PERFECT. */
val Agreement.strength: AgreementStrength? get() {
    val value = kappa ?: return if (agreed == checked) AgreementStrength.ALMOST_PERFECT else null
    return when {
        value < 0.0 -> AgreementStrength.POOR
        value <= SLIGHT_MAX -> AgreementStrength.SLIGHT
        value <= FAIR_MAX -> AgreementStrength.FAIR
        value <= MODERATE_MAX -> AgreementStrength.MODERATE
        value <= SUBSTANTIAL_MAX -> AgreementStrength.SUBSTANTIAL
        else -> AgreementStrength.ALMOST_PERFECT
    }
}

/** Kappa with two decimals, like "0.81" or "-0.05". Common code has no String.format. */
fun formatKappa(kappa: Double): String {
    val hundredths = (kappa * PERCENT).roundToInt()
    val sign = if (hundredths < 0) "-" else ""
    val whole = abs(hundredths) / PERCENT
    val fraction = (abs(hundredths) % PERCENT).toString().padStart(2, '0')
    return "$sign$whole.$fraction"
}

private const val PERCENT = 100
private const val SLIGHT_MAX = 0.2
private const val FAIR_MAX = 0.4
private const val MODERATE_MAX = 0.6
private const val SUBSTANTIAL_MAX = 0.8
