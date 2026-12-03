package app.viva.student

/**
 * The student's guess, before seeing the result, of how much they explained correctly (SPEC 5.9).
 * Five equal ranges from 0 to 100 %.
 */
enum class SelfEstimate {
    ALMOST_NONE,
    SOME,
    ABOUT_HALF,
    MOST,
    ALMOST_ALL,
    ;

    val lowPercent: Int get() = ordinal * RANGE_WIDTH
    val highPercent: Int get() = lowPercent + RANGE_WIDTH
}

/** How the guess compares with the score. */
enum class Calibration { OVERESTIMATED, ON_TARGET, UNDERESTIMATED }

/**
 * Compares the guess with the score. A score within [tolerance] points of the guessed range counts as
 * on target, because the five ranges are coarse.
 */
fun calibrate(estimate: SelfEstimate, scorePercent: Int, tolerance: Int = CALIBRATION_TOLERANCE): Calibration = when {
    scorePercent < estimate.lowPercent - tolerance -> Calibration.OVERESTIMATED
    scorePercent > estimate.highPercent + tolerance -> Calibration.UNDERESTIMATED
    else -> Calibration.ON_TARGET
}

const val CALIBRATION_TOLERANCE = 10
private const val RANGE_WIDTH = 20
