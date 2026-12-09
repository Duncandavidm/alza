package app.monavi.features.onboarding

import app.monavi.core.FinancialSnapshot
import app.monavi.core.AppCountry
import app.monavi.core.FinancialSnapshot.DebtInput
import app.monavi.core.FinancialSnapshot.Health
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

internal fun bd(value: Number) = BigDecimal(value.toString())

internal fun assertAmount(expected: Number, actual: BigDecimal?) {
    assertNotNull("monto nulo, se esperaba $expected", actual)
    assertEquals("se esperaba $expected y llegó $actual", 0, bd(expected).compareTo(actual))
}

/** Port de MonAviTests/FinancialSnapshotTests.swift (la parte de la foto financiera). */
class FinancialSnapshotTest {
    private var saved = AppCountry.PANAMA

    @Before fun setUp() {
        saved = AppCountry.current
        AppCountry.current = AppCountry.PANAMA
    }

    @After fun tearDown() {
        AppCountry.current = saved
    }

    private fun snapshot(
        income: Int,
        fixed: Int,
        debts: List<DebtInput> = emptyList(),
        cash: Int = 0,
        savings: Int = 0,
        realIncome: Int? = null,
        realSpending: Int? = null,
        realMonths: Int = 0,
    ) = FinancialSnapshot(bd(income), bd(fixed), debts, bd(cash), bd(savings), realIncome = realIncome?.let(::bd), realSpending = realSpending?.let(::bd), realMonths = realMonths)

    @Test fun healthyProfileIsOnTrackWithoutRealData() {
        val s = snapshot(2000, 700, cash = 1500, savings = 1000)
        assertAmount(1300, s.freeMoney)
        assertEquals(0.35, s.fixedShare!!, 0.001)
        assertEquals(Health.ON_TRACK, s.health)
        assertEquals("📝", s.nextStep.emoji)
        assertTrue(s.plan.isNotEmpty() && s.plan.size <= 3)
    }

    @Test fun creditUtilizationAndPlan() {
        val card = DebtInput("Tarjeta", bd(1600), creditLimit = bd(2000), minimumPayment = bd(80))
        val s = snapshot(1500, 650, listOf(card), cash = 300)
        assertEquals(0.8, s.creditUtilization!!, 0.001)
        assertEquals(Health.AT_RISK, s.health)
        assertTrue(s.plan.any { "Baja Tarjeta a menos de $600" in it.text })
        assertTrue(s.observations.any { "usas el 80%" in it.text })
    }

    @Test fun overdueDebtComesFirstInPlan() {
        val loan = DebtInput("Préstamo", bd(900), minimumPayment = bd(120), isOverdue = true)
        val s = snapshot(1200, 400, listOf(loan), cash = 100)
        assertEquals(Health.AT_RISK, s.health)
        assertTrue(s.plan.first().text.contains("Ponte al día con Préstamo"))
    }

    @Test fun missingMinimumIsThreePercent() {
        assertAmount(30, FinancialSnapshot.minimum(DebtInput("Visa", bd(1000))))
    }

    @Test fun commitmentsAboveIncome() {
        val s = snapshot(800, 950)
        assertAmount(-150, s.freeMoney)
        assertEquals(Health.AT_RISK, s.health)
        assertTrue(s.plan.any { "Recorta $150" in it.text })
    }

    @Test fun noIncome() {
        val s = snapshot(0, 300)
        assertNull(s.fixedShare)
        assertFalse(s.hasEnoughData)
        assertTrue(s.observations.any { "No anotaste un ingreso fijo" in it.text })
    }

    @Test fun moneyFormat() {
        assertEquals("$1,600", FinancialSnapshot.money(bd(1600)))
        assertEquals("$52.30", FinancialSnapshot.money(BigDecimal("52.3")))
    }

    @Test fun overIndebted() {
        val card = DebtInput("Visa", bd(3000), creditLimit = bd(5000), minimumPayment = bd(300))
        val loan = DebtInput("Préstamo", bd(4000), minimumPayment = bd(250))
        val s = snapshot(1200, 300, listOf(card, loan), cash = 100)
        assertEquals(550.0 / 1200.0, s.paymentShare!!, 0.001)
        assertEquals(FinancialSnapshot.DebtLevel.HIGH, s.debtLevel)
        val alert = s.debtAlert!!
        assertEquals("Te estás sobreendeudando", alert.title)
        assertTrue(alert.message, "Debes $7,000, el 583% de lo que ganas en un mes" in alert.message)
        assertTrue("46% de tus ingresos" in alert.message)
        assertAmount(328, s.incomeNeededIncrease)
        assertTrue(s.plan.any { "aumenta tus ingresos en unos $328" in it.text })
    }

    @Test fun healthyDebtHasNoAlert() {
        val card = DebtInput("Visa", bd(200), creditLimit = bd(2000), minimumPayment = bd(25))
        val s = snapshot(2500, 800, listOf(card), cash = 2000, savings = 1000)
        assertEquals(FinancialSnapshot.DebtLevel.HEALTHY, s.debtLevel)
        assertNull(s.debtAlert)
    }

    @Test fun fourLevelsWithRealData() {
        val healthy = snapshot(2000, 700, cash = 1000, savings = 4000, realIncome = 2000, realSpending = 1600, realMonths = 3)
        assertEquals(Health.HEALTHY, healthy.health)
        assertEquals("🌱", healthy.nextStep.emoji)

        val noCushion = snapshot(1500, 600, cash = 800, realIncome = 1500, realSpending = 1450, realMonths = 2)
        assertEquals(Health.NEEDS_WORK, noCushion.health)
        assertTrue(noCushion.nextStep.text, "Te faltan $650" in noCushion.nextStep.text)

        val shortFund = snapshot(2000, 700, cash = 500, savings = 2500, realIncome = 2000, realSpending = 1700, realMonths = 3)
        assertEquals(Health.ON_TRACK, shortFund.health)
        assertTrue(shortFund.nextStep.text, "Te faltan $2,100" in shortFund.nextStep.text)

        val over = snapshot(1200, 500, cash = 3000, savings = 3000, realIncome = 1200, realSpending = 1350, realMonths = 2)
        assertEquals(Health.AT_RISK, over.health)
        assertEquals(Health.AT_RISK, over.indicators.first { it.id == "savings" }.level)
    }

    @Test fun levelsAreOrdered() {
        assertEquals(listOf(Health.AT_RISK, Health.NEEDS_WORK, Health.ON_TRACK, Health.HEALTHY), Health.entries)
        assertEquals(Health.ON_TRACK, Health.NEEDS_WORK.next)
        assertNull(Health.HEALTHY.next)
    }
}
