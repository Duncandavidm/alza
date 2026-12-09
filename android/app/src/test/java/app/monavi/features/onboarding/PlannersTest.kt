package app.monavi.features.onboarding

import app.monavi.features.onboarding.FinancialSnapshot.DebtInput
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

/** Port de GoalPlannerTests.swift y BudgetRecommenderTests.swift (lo que usa el onboarding). */
class PlannersTest {
    private var saved = AppCountryLocal.PANAMA

    @Before fun setUp() {
        saved = AppCountryLocal.current
        AppCountryLocal.current = AppCountryLocal.PANAMA
    }

    @After fun tearDown() {
        AppCountryLocal.current = saved
    }

    private fun snapshot(income: Int, fixed: Int, debts: List<DebtInput> = emptyList()) =
        FinancialSnapshot(bd(income), bd(fixed), debts, BigDecimal.ZERO, BigDecimal.ZERO)

    private fun plan(target: Int, months: Int, s: FinancialSnapshot) =
        GoalPlannerLocal.plan(listOf(GoalPlannerLocal.Request(bd(target), months)), s)[0]

    @Test fun tenDollarsLeftIsNotAskedForTwoHundred() {
        val p = plan(2400, 12, snapshot(1000, 990))
        assertTrue(p.monthly <= bd(10))
        assertFalse(p.onTime)
        assertTrue(p.tooFar)
    }

    @Test fun fitsOnTime() {
        val p = plan(2400, 12, snapshot(2000, 1000))
        assertAmount(200, p.monthly)
        assertEquals(12, p.months)
        assertEquals(1, p.startMonth)
        assertTrue(p.onTime)
        assertFalse(p.debtsFirst)
    }

    @Test fun tooTightTakesLonger() {
        val p = plan(3600, 12, snapshot(2000, 1600))
        assertAmount(200, p.monthly)
        assertEquals(18, p.months)
        assertFalse(p.onTime)
        assertFalse(p.tooFar)
    }

    @Test fun expensiveDebtGoesFirst() {
        val card = DebtInput("Tarjeta", bd(3000), minimumPayment = bd(90), monthlyRate = bd(4))
        val p = plan(2400, 12, snapshot(1500, 700, listOf(card)))
        assertTrue(p.debtsFirst)
        assertAmount(71, p.monthly)
        assertEquals(10, p.debtFreeMonths)
        assertAmount(200, p.laterMonthly)
        assertEquals(19, p.months)
    }

    @Test fun noFreeMoney() {
        val p = plan(1000, 12, snapshot(1000, 1100))
        assertAmount(0, p.monthly)
        assertEquals(0, p.startMonth)
        assertNull(p.months)
        assertTrue(p.tooFar)
    }

    @Test fun secondGoalWaitsForTheFirst() {
        val plans = GoalPlannerLocal.plan(
            listOf(GoalPlannerLocal.Request(bd(2400), 12), GoalPlannerLocal.Request(bd(600), 12)),
            snapshot(2000, 1600),
        )
        assertEquals(12, plans[0].months)
        assertEquals(13, plans[1].startMonth)
        assertAmount(50, plans[1].monthly)
        assertEquals(24, plans[1].months)
    }

    private fun BudgetRecommenderLocal.Recommendation.total(group: BudgetRecommenderLocal.Group) =
        lines.filter { it.group == group }.fold(BigDecimal.ZERO) { acc, line -> acc + line.amount }

    @Test fun plainIncomeFollowsTheSplit() {
        val r = BudgetRecommenderLocal.recommend(bd(1500))
        assertAmount(1500, r.lines.fold(BigDecimal.ZERO) { acc, line -> acc + line.amount })
        assertAmount(900, r.total(BudgetRecommenderLocal.Group.BASICS))
        assertAmount(150, r.total(BudgetRecommenderLocal.Group.LUXURIES))
        assertAmount(150, r.total(BudgetRecommenderLocal.Group.EDUCATION))
        assertAmount(300, r.total(BudgetRecommenderLocal.Group.SAVINGS))
        assertNull(r.note)
    }

    @Test fun neverSpendsMoreThanIncome() {
        val cases = listOf(
            Triple(1500, mapOf("Vivienda" to 650), 80),
            Triple(800, mapOf("Vivienda" to 450, "Servicios" to 90), 60),
            Triple(3000, mapOf("Vivienda" to 700, "Suscripciones" to 120, "Educación" to 250), 0),
            Triple(1000, mapOf("Suscripciones" to 200), 0),
            Triple(999, emptyMap(), 0),
            Triple(2500, mapOf("Vivienda" to 900, "Otro" to 150, "Suscripciones" to 15), 120),
        )
        for ((income, fixed, debts) in cases) {
            val r = BudgetRecommenderLocal.recommend(bd(income), fixed.mapValues { bd(it.value) }, bd(debts))
            val total = r.lines.fold(BigDecimal.ZERO) { acc, line -> acc + line.amount }
            assertTrue("ingreso $income, fijos $fixed: $total", total <= bd(income))
            assertTrue(r.lines.all { it.amount.signum() >= 0 })
            val luxuryCap = maxOf(bd(income).dv(bd(10)), bd(fixed["Suscripciones"] ?: 0))
            assertTrue(r.total(BudgetRecommenderLocal.Group.LUXURIES) <= luxuryCap)
        }
    }

    @Test fun fixedPaymentsReplaceTheirShare() {
        val r = BudgetRecommenderLocal.recommend(bd(3000), mapOf("Vivienda" to bd(700), "Suscripciones" to bd(120)))
        assertAmount(700, r.lines.first { it.id == "Vivienda" }.amount)
        val subs = r.lines.first { it.id == "Suscripciones" }
        assertAmount(120, subs.amount)
        assertTrue(subs.isFixed)
    }

    @Test fun overspentFixedPaymentsWarn() {
        val r = BudgetRecommenderLocal.recommend(bd(700), mapOf("Vivienda" to bd(450), "Suscripciones" to bd(60)))
        assertNotNull(r.note)
        assertNull(r.lines.firstOrNull { it.id == "_invest" })
    }
}
