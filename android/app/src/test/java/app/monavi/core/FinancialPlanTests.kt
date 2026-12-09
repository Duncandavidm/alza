package app.monavi.core

import app.monavi.core.plan.FinancialPlan
import app.monavi.core.plan.FinancialPlanLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant

class FinancialPlanTests {
    @Before
    fun setUp() = resetCountry(AppCountry.PANAMA)

    private fun plan(
        income: Int = 1500, fixed: Int = 600, debts: List<FinancialSnapshot.DebtInput> = listOf(),
        cash: Int = 0, savings: Int = 0, realSpending: Int? = 1000, realIncome: Int? = 1500,
        accounts: Int = 1, transactions: Int = 40, days: Int = 22, budgets: Int = 3, variable: Boolean = false,
    ): FinancialPlan {
        val snapshot = FinancialSnapshot(monthlyIncome = income, fixedExpenses = fixed, debts = debts, cash = cash, savings = savings).copy(
            hasVariableIncome = variable,
            realIncome = realIncome?.let { BigDecimal(it) },
            realSpending = realSpending?.let { BigDecimal(it) },
            realMonths = if (realSpending == null) 0 else 3,
        )
        return FinancialPlan(
            FinancialPlan.Inputs(snapshot = snapshot, accountsCount = accounts, recentTransactions = transactions, trackedDays30 = days, budgetsCount = budgets),
            country = AppCountry.PANAMA,
        )
    }

    @Test
    fun testNewUserStartsAtStepOne() {
        val p = plan(realSpending = null, realIncome = null, transactions = 5, days = 3, budgets = 0)
        assertEquals(1, p.currentStep?.number)
        assertFalse(p.readiness.isReady)
    }

    @Test
    fun testExpensiveCardBlocksInvestingWithAnnualRate() {
        val card = FinancialSnapshot.DebtInput(name = "Visa", balance = d(900), monthlyRate = d(2))
        val p = plan(debts = listOf(card), cash = 5000)
        assertFalse(p.readiness.isReady)
        assertTrue(p.readiness.blockers.any { it.contains("Visa") && it.contains("24%") })
        assertEquals(5, p.currentStep?.number)
    }

    @Test
    fun testCheapDebtDoesNotBlock() {
        val loan = FinancialSnapshot.DebtInput(name = "Auto", balance = d(8000), monthlyRate = d("0.7"))
        val p = plan(debts = listOf(loan), cash = 4000)
        assertTrue(p.expensiveDebts.isEmpty())
    }

    @Test
    fun testEmergencyFundSteps() {
        // Gasta 1000 al mes: con 1500 tiene el colchón inicial pero no el completo (3000).
        val p = plan(cash = 1500)
        assertEquals(FinancialPlan.Status.DONE, p.steps[3].status)
        assertEquals(6, p.currentStep?.number)
        assertTrue(p.readiness.blockers.any { it.contains("fondo de emergencia") })
    }

    @Test
    fun testReadyToInvest() {
        val p = plan(cash = 3500)
        assertTrue(p.readiness.isReady)
        assertEquals(7, p.completedCount)
        assertNull(p.currentStep)
    }

    @Test
    fun testVariableIncomeNeedsSixMonths() {
        val p = plan(cash = 3500, variable = true)
        assertNotEquals(FinancialPlan.Status.DONE, p.steps[5].status)
    }

    @Test
    fun testOverspendingBlocks() {
        val p = plan(cash = 9000, realSpending = 1800, realIncome = 1500)
        assertTrue(p.readiness.blockers.any { it.contains("gastas") })
    }

    @Test
    fun testColombiaUsesHigherExpensiveThreshold() {
        val snapshot = FinancialSnapshot(
            monthlyIncome = 3_000_000, fixedExpenses = 1_200_000,
            debts = listOf(FinancialSnapshot.DebtInput(name = "Crédito", balance = d(2_000_000), monthlyRate = d("1.7"))),
            cash = 0, savings = 0,
        ).copy(realSpending = d(2_000_000), realIncome = d(3_000_000), realMonths = 3)
        val inputs = FinancialPlan.Inputs(snapshot = snapshot, accountsCount = 1, recentTransactions = 40, trackedDays30 = 22, budgetsCount = 3)
        assertTrue(FinancialPlan(inputs, country = AppCountry.COLOMBIA).expensiveDebts.isEmpty())
        assertEquals(1, FinancialPlan(inputs, country = AppCountry.PANAMA).expensiveDebts.size)
        // Colombia redondea lo que hay que apartar a montos en pesos.
        assertTrue(FinancialPlan(inputs, country = AppCountry.COLOMBIA).steps[3].mission.contains("000"))
    }

    @Test
    fun testTrackedDaysCountsDistinctDays() {
        val calendar = MonAviCalendar.current
        val today = calendar.localDate(Instant.now())
        val now = calendar.date(today.year, today.monthValue, today.dayOfMonth, 12)
        val dates = listOf(now, now.minusSeconds(3600), now.minusSeconds(86400L * 2), now.minusSeconds(86400L * 40))
        assertEquals(2, FinancialPlanLoader.trackedDays(dates, now = now))
    }
}
