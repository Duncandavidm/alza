package app.monavi.core

import app.monavi.core.savings.GoalPlanner
import app.monavi.core.savings.SavingsAutomationMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

/** Metas que caben en el bolsillo (1.1.5): la cuota sale de lo libre y, con deudas caras, primero van las deudas. */
class GoalPlannerTests {
    @Before
    fun setUp() = resetCountry(AppCountry.PANAMA)

    private val tenPercent: BigDecimal = BigDecimal.ONE.dividedBy(10)

    private fun snapshot(income: Int, fixed: Int, debts: List<FinancialSnapshot.DebtInput> = listOf()): FinancialSnapshot =
        FinancialSnapshot(monthlyIncome = income, fixedExpenses = fixed, debts = debts, cash = 0, savings = 0)

    private fun plan(target: Int, months: Int, snapshot: FinancialSnapshot): GoalPlanner.Plan =
        GoalPlanner.plan(listOf(GoalPlanner.Request(target = d(target), preferredMonths = months)), snapshot = snapshot)[0]

    /** Le quedan $10 al mes: no se le piden $200; la meta queda lejísimos. */
    @Test
    fun testTenDollarsLeftIsNotAskedForTwoHundred() {
        val result = plan(2_400, 12, snapshot(1_000, 990))
        assertTrue(result.monthly <= BigDecimal(10))
        assertFalse(result.onTime)
        assertTrue(result.tooFar)
        assertFalse(GoalPlanner.text(result).isEmpty())
    }

    @Test
    fun testFitsOnTime() {
        val result = plan(2_400, 12, snapshot(2_000, 1_000))
        assertDec(200, result.monthly)
        assertEquals(12, result.months)
        assertEquals(1, result.startMonth)
        assertTrue(result.onTime)
        assertFalse(result.debtsFirst)
    }

    /** Libres $400: la mitad ($200) va a metas, no los $300 que pide el plazo. */
    @Test
    fun testTooTightTakesLonger() {
        val result = plan(3_600, 12, snapshot(2_000, 1_600))
        assertDec(200, result.monthly)
        assertEquals(18, result.months)
        assertFalse(result.onTime)
        assertFalse(result.tooFar)
    }

    /** Tarjeta al 4 % al mes: mientras la paga aparta poco ($71); al terminar (mes 10) sube. */
    @Test
    fun testExpensiveDebtGoesFirst() {
        val card = FinancialSnapshot.DebtInput(name = "Tarjeta", balance = d(3_000), minimumPayment = d(90), monthlyRate = d(4))
        val result = plan(2_400, 12, snapshot(1_500, 700, listOf(card)))
        assertTrue(result.debtsFirst)
        assertDec(71, result.monthly)
        assertEquals(10, result.debtFreeMonths)
        assertDec(200, result.laterMonthly)
        assertEquals(19, result.months)
        assertFalse(result.onTime)
    }

    @Test
    fun testOverdueDebtGoesFirst() {
        val loan = FinancialSnapshot.DebtInput(name = "Préstamo", balance = d(500), minimumPayment = d(50), isOverdue = true)
        assertTrue(GoalPlanner.debtsFirst(snapshot(2_000, 800, listOf(loan))))
    }

    @Test
    fun testCheapDebtDoesNotBlockSaving() {
        val car = FinancialSnapshot.DebtInput(name = "Auto", balance = d(1_000), minimumPayment = d(100), monthlyRate = d(1))
        assertFalse(GoalPlanner.debtsFirst(snapshot(3_000, 1_000, listOf(car))))
    }

    @Test
    fun testNoFreeMoney() {
        val tight = snapshot(1_000, 1_100)
        val result = plan(1_000, 12, tight)
        assertDec(0, result.monthly)
        assertEquals(0, result.startMonth)
        assertNull(result.months)
        assertTrue(result.tooFar)
        assertFalse(GoalPlanner.text(result).isEmpty())
        assertDec(0, GoalPlanner.payYourselfFirstShare(tight))
        assertNull(SavingsAutomationMath.payYourselfFirstAmount(income = d(1_000), share = d(0)))
    }

    /** Dos metas con $200 libres: la primera toma lo suyo y la segunda espera a que termine. */
    @Test
    fun testSecondGoalWaitsForTheFirst() {
        val plans = GoalPlanner.plan(
            listOf(GoalPlanner.Request(d(2_400), 12), GoalPlanner.Request(d(600), 12)),
            snapshot = snapshot(2_000, 1_600),
        )
        assertEquals(12, plans[0].months)
        assertEquals(13, plans[1].startMonth)
        assertDec(50, plans[1].monthly)
        assertEquals(24, plans[1].months)
    }

    @Test
    fun testGoalsShareWhatIsLeft() {
        val plans = GoalPlanner.plan(
            listOf(GoalPlanner.Request(d(1_200), 12), GoalPlanner.Request(d(2_400), 12)),
            snapshot = snapshot(2_000, 1_600),
        )
        assertDec(100, plans[0].monthly)
        assertEquals(12, plans[0].months)
        assertDec(100, plans[1].monthly)
        assertEquals(18, plans[1].months)
    }

    @Test
    fun testPayYourselfFirstShare() {
        assertDec(tenPercent, GoalPlanner.payYourselfFirstShare(snapshot(2_000, 1_000)))
        assertDec(tenPercent, GoalPlanner.payYourselfFirstShare(snapshot(0, 0)))

        val card = FinancialSnapshot.DebtInput(name = "Tarjeta", balance = d(3_000), minimumPayment = d(90), monthlyRate = d(4))
        val withDebt = snapshot(1_500, 700, listOf(card))
        val share = GoalPlanner.payYourselfFirstShare(withDebt)
        assertTrue(share > BigDecimal.ZERO)
        assertTrue(share < tenPercent)
        val amount = SavingsAutomationMath.payYourselfFirstAmount(income = d(1_500), share = share) ?: BigDecimal.ZERO
        assertTrue(amount >= BigDecimal(70))
        assertTrue(amount <= BigDecimal(71))
    }
}
