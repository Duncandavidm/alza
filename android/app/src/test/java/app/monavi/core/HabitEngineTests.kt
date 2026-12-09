package app.monavi.core

import app.monavi.core.levels.HabitEngine
import app.monavi.core.levels.HabitEngine.ContributionStatus
import app.monavi.core.levels.HabitEngine.XPSource
import app.monavi.core.levels.HabitLevel
import app.monavi.data.model.Budget
import app.monavi.data.model.BudgetPeriod
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.SavingsContribution
import app.monavi.data.model.SavingsGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

class HabitEngineTests {
    private val calendar = MonAviCalendar(PANAMA, firstWeekday = 2)

    private val userId = UUID.randomUUID().toString()
    private val accountId = UUID.randomUUID().toString()

    private fun date(year: Int, month: Int, day: Int, hour: Int = 12): Instant = calendar.date(year, month, day, hour)

    private val engine: HabitEngine get() = HabitEngine(calendar = calendar, now = date(2026, 11, 15))

    private fun transaction(amount: Int, type: MovementType, category: String? = null, occurred: Instant, created: Instant? = null) =
        FinanceTransaction(
            id = UUID.randomUUID().toString(),
            userId = userId,
            accountId = accountId,
            amount = type.signedAmount(BigDecimal(amount)),
            movementType = type,
            category = category,
            description = null,
            tags = emptyList(),
            originalCurrency = null,
            originalAmount = null,
            occurredAt = occurred,
            createdAt = created ?: occurred,
        )

    private fun goal(target: Int = 100) = SavingsGoal(
        id = UUID.randomUUID().toString(),
        userId = userId,
        name = "Viaje",
        emoji = "✈️",
        targetAmount = d(target),
        targetDate = "2027-06-01",
        currentAmount = BigDecimal.ZERO,
        accountId = null,
        createdAt = date(2026, 9, 1),
        updatedAt = date(2026, 9, 1),
    )

    private fun contribution(amount: Int, goal: SavingsGoal, on: Instant) =
        SavingsContribution(id = UUID.randomUUID().toString(), userId = userId, goalId = goal.id, amount = d(amount), createdAt = on)

    private fun input(
        transactions: List<FinanceTransaction> = emptyList(),
        budgets: List<Budget> = emptyList(),
        goals: List<SavingsGoal> = emptyList(),
        contributions: List<SavingsContribution> = emptyList(),
        receipts: List<Instant> = emptyList(),
    ) = HabitEngine.Input(transactions, budgets, goals, contributions, receipts)

    private fun budget() = Budget(
        id = UUID.randomUUID().toString(),
        userId = userId,
        category = "Comida",
        period = BudgetPeriod.MONTHLY,
        limitAmount = d(300),
        color = null,
        createdAt = date(2026, 9, 20),
        updatedAt = date(2026, 9, 20),
    )

    // MARK: - Racha

    @Test
    fun testStreakUsesCreatedAtNotOccurredAt() {
        val transactions = listOf(
            transaction(5, MovementType.GASTO, occurred = date(2026, 11, 15)),
            transaction(5, MovementType.GASTO, occurred = date(2026, 11, 14)),
            transaction(5, MovementType.GASTO, occurred = date(2026, 11, 13)),
            // Fechado hacia atras, pero anotado hoy: no alarga la racha.
            transaction(5, MovementType.GASTO, occurred = date(2026, 11, 12), created = date(2026, 11, 15)),
        )
        val progress = engine.progress(input(transactions = transactions))
        assertEquals(3, progress.currentStreak)
        assertEquals(3 * HabitEngine.Rules.xpPerLoggedDay, progress.xpBySource[XPSource.LOGGING])
    }

    @Test
    fun testStreakStillCountsIfTodayNotLoggedYet() {
        val transactions = listOf(
            transaction(5, MovementType.GASTO, occurred = date(2026, 11, 14)),
            transaction(5, MovementType.GASTO, occurred = date(2026, 11, 13)),
        )
        assertEquals(2, engine.progress(input(transactions = transactions)).currentStreak)
    }

    // MARK: - Ahorro

    @Test
    fun testBackedContributionMaturesAfter30Days() {
        val viaje = goal()
        val progress = engine.progress(input(
            transactions = listOf(
                transaction(1000, MovementType.INGRESO, occurred = date(2026, 10, 1)),
                transaction(200, MovementType.GASTO, occurred = date(2026, 10, 2)),
            ),
            goals = listOf(viaje),
            contributions = listOf(contribution(100, viaje, date(2026, 10, 5))),
        ))
        assertEquals(ContributionStatus.Matured, progress.contributionReviews.firstOrNull()?.status)
        assertEquals(HabitEngine.Rules.xpPerSavingsWeek, progress.xpBySource[XPSource.SAVINGS])
        assertTrue(progress.badges.first { it.id == "goal_done" }.isEarned)
    }

    @Test
    fun testContributionWithoutRecordedIncomeDoesNotCount() {
        val viaje = goal()
        val progress = engine.progress(input(
            goals = listOf(viaje),
            contributions = listOf(contribution(100, viaje, date(2026, 10, 5))),
        ))
        assertEquals(ContributionStatus.Unbacked, progress.contributionReviews.firstOrNull()?.status)
        assertNull(progress.xpBySource[XPSource.SAVINGS])
    }

    @Test
    fun testContributionsAboveMonthlySurplusDoNotCount() {
        val viaje = goal()
        val progress = engine.progress(input(
            transactions = listOf(transaction(150, MovementType.INGRESO, occurred = date(2026, 10, 1))),
            goals = listOf(viaje),
            contributions = listOf(
                contribution(100, viaje, date(2026, 10, 5)),
                contribution(100, viaje, date(2026, 10, 6)),
            ),
        ))
        val statuses = progress.contributionReviews.map { it.status }
        assertEquals(1, statuses.count { it == ContributionStatus.Matured })
        assertEquals(1, statuses.count { it == ContributionStatus.Unbacked })
    }

    @Test
    fun testWithdrawalBeforeMaturingBreaksContribution() {
        val viaje = goal()
        val progress = engine.progress(input(
            transactions = listOf(transaction(1000, MovementType.INGRESO, occurred = date(2026, 10, 1))),
            goals = listOf(viaje),
            contributions = listOf(
                contribution(100, viaje, date(2026, 10, 5)),
                contribution(-50, viaje, date(2026, 10, 15)),
            ),
        ))
        assertEquals(ContributionStatus.Broken, progress.contributionReviews.firstOrNull()?.status)
        assertNull(progress.xpBySource[XPSource.SAVINGS])
    }

    @Test
    fun testRecentContributionIsMaturing() {
        val viaje = goal()
        val progress = engine.progress(input(
            transactions = listOf(transaction(1000, MovementType.INGRESO, occurred = date(2026, 11, 1))),
            goals = listOf(viaje),
            contributions = listOf(contribution(100, viaje, date(2026, 11, 10))),
        ))
        assertEquals(ContributionStatus.Maturing(on = date(2026, 12, 10)), progress.contributionReviews.firstOrNull()?.status)
    }

    // MARK: - Presupuestos

    @Test
    fun testMonthlyBudgetNeedsLoggingToCount() {
        val budget = budget()

        // Octubre: 12 dias anotados, 250 en comida -> cumplido.
        val transactions = (1..12).map { day ->
            transaction(10, MovementType.GASTO, category = "Otro", occurred = date(2026, 10, day))
        }.toMutableList()
        transactions.add(transaction(250, MovementType.GASTO, category = "Comida", occurred = date(2026, 10, 20)))

        val met = engine.progress(input(transactions = transactions, budgets = listOf(budget)))
        assertEquals(HabitEngine.Rules.xpPerMonthlyBudgetMet, met.xpBySource[XPSource.BUDGETS])

        // Un mes sin anotar casi nada no cuenta como "cumplido".
        val empty = engine.progress(input(
            transactions = listOf(transaction(10, MovementType.GASTO, category = "Comida", occurred = date(2026, 10, 3))),
            budgets = listOf(budget),
        ))
        assertNull(empty.xpBySource[XPSource.BUDGETS])
    }

    // MARK: - Tope y niveles

    @Test
    fun testMonthlyCap() {
        // 20 presupuestos mensuales cumplidos en octubre (20 x 30 = 600): se dan al
        // cerrar el periodo (1 de noviembre), asi que noviembre queda topado en 400.
        val budgets = (0 until 20).map { budget() }
        val transactions = (1..12).map { day ->
            transaction(10, MovementType.GASTO, category = "Otro", occurred = date(2026, 10, day))
        }
        val progress = engine.progress(input(transactions = transactions, budgets = budgets))
        assertEquals(HabitEngine.Rules.monthlyXPCap, progress.xpThisMonth)
        assertEquals(12 * HabitEngine.Rules.xpPerLoggedDay + HabitEngine.Rules.monthlyXPCap, progress.totalXP)
    }

    @Test
    fun testVerifiedReceiptsGiveNoPoints() {
        // Las facturas DGI dan cashback, no puntos: solo cuentan para las insignias.
        val receipts = (0 until 10).map { date(2026, 10, 10) }
        val progress = engine.progress(input(receipts = receipts))
        assertEquals(0, progress.totalXP)
        assertTrue(progress.earnedBadges.any { it.id == "receipt_1" })
    }

    @Test
    fun testServerTotalsDriveTheLevel() {
        val local = engine.progress(input(
            transactions = listOf(transaction(5, MovementType.GASTO, occurred = date(2026, 11, 14))),
        ))
        val server = local.withServerTotals(totalXP = 260, xpThisMonth = 1_000)
        assertTrue(server.isFromServer)
        assertEquals(260, server.totalXP)
        assertEquals(3, server.level.number)
        assertEquals(HabitEngine.Rules.monthlyXPCap, server.xpThisMonth)
        assertEquals(local.xpBySource, server.xpBySource)
    }

    @Test
    fun testLevels() {
        assertEquals(1, HabitLevel.level(0).number)
        assertEquals(1, HabitLevel.level(99).number)
        assertEquals(2, HabitLevel.level(100).number)
        assertEquals(10, HabitLevel.level(100_000).number)
        assertNull(HabitLevel.level(100_000).nextLevelXP)
        assertEquals(0.5, HabitLevel.level(175).progress(175), 0.001)
    }
}
