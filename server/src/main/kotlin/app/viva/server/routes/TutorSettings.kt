package app.viva.server.routes

import app.viva.server.ai.Tutor
import app.viva.tutor.TokenPrice
import app.viva.tutor.TutorAllowance

/**
 * The tutor, its price and the per-student daily limit. [today] is the UTC date, such as `2026-12-15`;
 * [clock] stamps the logged chat in milliseconds.
 */
class TutorSettings(
    val tutor: Tutor,
    val price: TokenPrice,
    val allowance: TutorAllowance,
    val today: () -> String,
    val clock: () -> Long = System::currentTimeMillis,
)
