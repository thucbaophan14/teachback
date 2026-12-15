package app.viva.tutor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TutorBudgetTest {
    private val price = TokenPrice(inputUsdPerMillion = 4.0, outputUsdPerMillion = 20.0)
    private val allowance = TutorAllowance.ofUsd(1.0)

    @Test
    fun costIsTokensTimesPricePerMillionInMicroDollars() {
        // 10 000 × $4 / 1M + 1 000 × $20 / 1M = $0.04 + $0.02.
        assertEquals(60_000, price.costMicroUsd(inputTokens = 10_000, outputTokens = 1_000))
        assertEquals(0, price.costMicroUsd(0, 0))
    }

    @Test
    fun costIsRoundedUp() {
        assertEquals(1, TokenPrice(0.1, 0.0).costMicroUsd(inputTokens = 1, outputTokens = 0))
    }

    @Test
    fun negativePricesAndLimitsAreRejected() {
        assertFailsWith<IllegalArgumentException> { TokenPrice(-1.0, 1.0) }
        assertFailsWith<IllegalArgumentException> { TutorAllowance.ofUsd(-0.5) }
    }

    @Test
    fun oneDollarIsOneMillionMicroDollars() {
        assertEquals(1_000_000, allowance.dailyLimitMicroUsd)
        assertEquals(250_000, TutorAllowance.ofUsd(0.25).dailyLimitMicroUsd)
    }

    @Test
    fun spendingOfAnotherDayCountsAsNothing() {
        assertEquals(0, allowance.spentOn(null, "2026-12-15"))
        assertEquals(0, allowance.spentOn(DailySpend("2026-12-14", 900_000), "2026-12-15"))
        assertEquals(900_000, allowance.spentOn(DailySpend("2026-12-15", 900_000), "2026-12-15"))
    }

    @Test
    fun reservingAddsTheWorstCaseToTodaysSpending() {
        val (record, reservation) = assertNotNull(allowance.reserve(DailySpend("2026-12-15", 100), "2026-12-15", 500))
        assertEquals(DailySpend("2026-12-15", 600), record)
        assertEquals(Reservation("2026-12-15", 500), reservation)
    }

    @Test
    fun aCallThatCouldPassTheLimitIsRefused() {
        val today = DailySpend("2026-12-15", 999_000)
        assertNull(allowance.reserve(today, "2026-12-15", 1_001))
        assertNotNull(allowance.reserve(today, "2026-12-15", 1_000))
    }

    @Test
    fun aNewDayStartsFromZero() {
        val yesterday = DailySpend("2026-12-14", 1_000_000)
        val (record, _) = assertNotNull(allowance.reserve(yesterday, "2026-12-15", 50_000))
        assertEquals(DailySpend("2026-12-15", 50_000), record)
    }

    @Test
    fun settlingReplacesTheReservationWithTheRealCost() {
        val (record, reservation) = assertNotNull(allowance.reserve(null, "2026-12-15", 80_000))
        assertEquals(DailySpend("2026-12-15", 12_000), allowance.settle(record, reservation, actualMicroUsd = 12_000))
        assertEquals(DailySpend("2026-12-15", 0), allowance.settle(record, reservation, actualMicroUsd = 0))
    }

    @Test
    fun settlingAfterMidnightLeavesTheNewDayAlone() {
        val newDay = DailySpend("2026-12-16", 3_000)
        assertEquals(newDay, allowance.settle(newDay, Reservation("2026-12-15", 80_000), actualMicroUsd = 12_000))
    }

    @Test
    fun worstCaseCountsOneTokenPerCharacterAndTheFullOutput() {
        // 5 000 chars × $4 / 1M + 2 000 × $20 / 1M = $0.02 + $0.04.
        assertEquals(60_000, worstCaseCostMicroUsd(promptChars = 5_000, maxOutputTokens = 2_000, price = price))
    }
}
