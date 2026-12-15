package app.viva.tutor

import kotlin.math.ceil
import kotlin.math.roundToLong

/** Micro-dollars (millionths of a US dollar) in one dollar. Spending is counted in whole micro-dollars. */
const val MICRO_USD_PER_USD = 1_000_000L

/** A model's price in US dollars per million tokens, as the provider publishes it. */
data class TokenPrice(val inputUsdPerMillion: Double, val outputUsdPerMillion: Double) {
    init {
        require(inputUsdPerMillion >= 0 && outputUsdPerMillion >= 0) { "Token prices cannot be negative" }
    }

    /** What a call costs in micro-dollars, rounded up so spending is never under-counted. */
    fun costMicroUsd(inputTokens: Long, outputTokens: Long): Long =
        // Dollars per million tokens times tokens is micro-dollars.
        ceil(inputTokens * inputUsdPerMillion + outputTokens * outputUsdPerMillion).toLong()
}

/** What one student spent on the tutor on one day. [day] is an ISO date such as `2026-12-15` (UTC). */
data class DailySpend(val day: String, val spentMicroUsd: Long)

/** Money set aside for a call before it is made, so two calls at once cannot both pass the limit. */
data class Reservation(val day: String, val microUsd: Long)

/**
 * The per-student daily limit of the tutor. Before each call the worst case cost is reserved; after
 * the call the reservation is replaced by what the call really cost. A day starts from zero.
 */
class TutorAllowance(val dailyLimitMicroUsd: Long) {
    init {
        require(dailyLimitMicroUsd >= 0) { "The daily limit cannot be negative" }
    }

    /** What the student has spent on [day]; an older record counts as nothing spent. */
    fun spentOn(record: DailySpend?, day: String): Long = if (record?.day == day) record.spentMicroUsd else 0

    /**
     * Reserves [worstCaseMicroUsd] on [day]. Returns the new record and the reservation, or `null` when
     * the call could take today's spending over the limit.
     */
    fun reserve(record: DailySpend?, day: String, worstCaseMicroUsd: Long): Pair<DailySpend, Reservation>? {
        val spent = spentOn(record, day)
        if (spent + worstCaseMicroUsd > dailyLimitMicroUsd) return null
        return DailySpend(day, spent + worstCaseMicroUsd) to Reservation(day, worstCaseMicroUsd)
    }

    /**
     * Replaces [reservation] with the [actualMicroUsd] the call cost (0 when it failed). When the day
     * has changed since the reservation, the new day's record is left as it is.
     */
    fun settle(record: DailySpend, reservation: Reservation, actualMicroUsd: Long): DailySpend =
        if (record.day != reservation.day) {
            record
        } else {
            record.copy(spentMicroUsd = (record.spentMicroUsd - reservation.microUsd + actualMicroUsd).coerceAtLeast(0))
        }

    companion object {
        fun ofUsd(dailyLimitUsd: Double): TutorAllowance {
            require(dailyLimitUsd >= 0) { "The daily limit cannot be negative" }
            return TutorAllowance((dailyLimitUsd * MICRO_USD_PER_USD).roundToLong())
        }
    }
}

/**
 * The most a call can cost before it is made. Tokens are counted as one per character of the prompt,
 * far above the usual three to four characters per token, so the real cost stays below this.
 */
fun worstCaseCostMicroUsd(promptChars: Int, maxOutputTokens: Long, price: TokenPrice): Long =
    price.costMicroUsd(inputTokens = promptChars.toLong(), outputTokens = maxOutputTokens)
