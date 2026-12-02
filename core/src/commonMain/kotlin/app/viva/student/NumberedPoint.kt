package app.viva.student

import app.viva.model.PointResult
import app.viva.model.Review
import app.viva.model.Verdict

/** A key-point result with its position in the topic, so cards can say "Point 3" after sorting. */
data class NumberedPoint(val number: Int, val result: PointResult)

/** Order of the key-point cards on the result screen: problems first (SPEC 6.2). */
val ResultCardOrder: List<Verdict> = listOf(
    Verdict.INCORRECT,
    Verdict.PARTIAL,
    Verdict.MISSING,
    Verdict.NEEDS_REVIEW,
    Verdict.COVERED,
)

/** The review's point results, numbered from 1 in topic order, then sorted by [ResultCardOrder]. */
fun Review.cardsForStudent(): List<NumberedPoint> = pointResults
    .mapIndexed { index, result -> NumberedPoint(number = index + 1, result = result) }
    .sortedBy { ResultCardOrder.indexOf(it.result.effectiveVerdict) }
