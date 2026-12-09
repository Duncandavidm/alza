package app.monavi.core

import app.monavi.core.budgets.BudgetAdvice
import app.monavi.core.budgets.BudgetAdvisor
import app.monavi.core.budgets.BudgetBalancePlan
import app.monavi.core.budgets.BudgetPlanContext
import app.monavi.core.budgets.BudgetRecommender
import app.monavi.core.budgets.BudgetRecommender.Group
import app.monavi.data.model.Budget
import app.monavi.data.model.BudgetPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * Presupuesto recomendado (reparto 60/10/10/10/10) y sus consejos (1.1.2).
 * El plan nunca reparte mas de lo que entra (salvo que los pagos fijos ya
 * pasen del ingreso, y entonces avisa) y los consejos cuentan deudas y fijos.
 */
class BudgetRecommenderTests {
    @Before
    fun setUp() = resetCountry()

    private fun total(r: BudgetRecommender.Recommendation): BigDecimal = r.lines.map { it.amount }.sumDecimal()

    private fun fixed(vararg pairs: Pair<String, Int>): Map<String, BigDecimal> = pairs.associate { it.first to d(it.second) }

    @Test
    fun testPlainIncomeFollowsCeliaRubio() {
        val r = BudgetRecommender.recommend(income = d(1500))
        assertDec(1500, total(r))
        assertDec(900, r.total(Group.BASICS))      // 60 %
        assertDec(150, r.total(Group.LUXURIES))    // 10 %
        assertDec(150, r.total(Group.EDUCATION))   // 10 %
        assertDec(300, r.total(Group.SAVINGS))     // 10 % ahorro + 10 % inversión
        assertNull(r.note)
    }

    @Test
    fun testNeverSpendsMoreThanIncome() {
        val cases: List<Triple<Int, Map<String, BigDecimal>, Int>> = listOf(
            Triple(1500, fixed("Vivienda" to 650), 80),
            Triple(800, fixed("Vivienda" to 450, "Servicios" to 90), 60),
            Triple(3000, fixed("Vivienda" to 700, "Suscripciones" to 120, "Educación" to 250), 0),
            Triple(1000, fixed("Suscripciones" to 200), 0),
            Triple(999, emptyMap(), 0),
            Triple(2500, fixed("Vivienda" to 900, "Otro" to 150, "Suscripciones" to 15), 120),
        )
        for ((income, fixed, debts) in cases) {
            val r = BudgetRecommender.recommend(income = d(income), fixedByCategory = fixed, debtMinimums = d(debts))
            assertTrue("ingreso $income, fijos $fixed", total(r) <= d(income))
            assertTrue("sin montos negativos", r.lines.all { it.amount.signum() >= 0 })
            // Lujos dentro del 10 % (salvo que una suscripción fija ya pase de eso).
            assertTrue(r.total(Group.LUXURIES) <= maxOf(d(income).dividedBy(10), fixed["Suscripciones"] ?: BigDecimal.ZERO))
        }
    }

    @Test
    fun testFixedPaymentsReplaceTheirShare() {
        val r = BudgetRecommender.recommend(income = d(3000), fixedByCategory = fixed("Vivienda" to 700, "Suscripciones" to 120))
        assertDec(700, r.lines.firstOrNull { it.id == "Vivienda" }?.amount)
        assertDec(120, r.lines.firstOrNull { it.id == "Suscripciones" }?.amount)
        assertTrue(r.lines.firstOrNull { it.id == "Suscripciones" }?.isFixed == true)
    }

    @Test
    fun testOverspentFixedPaymentsWarn() {
        val r = BudgetRecommender.recommend(income = d(700), fixedByCategory = fixed("Vivienda" to 450, "Suscripciones" to 60))
        assertNotNull(r.note)
        assertNull(r.lines.firstOrNull { it.id == "_invest" })
    }

    @Test
    fun testTightMonthStillShowsEveryGroup() {
        // Pagos fijos y deudas por encima del ingreso: lujos, formación y
        // ahorro siguen apareciendo (en $0) para que se puedan usar.
        val r = BudgetRecommender.recommend(
            income = d(1300),
            fixedByCategory = fixed("Vivienda" to 650, "Servicios" to 127, "Otro" to 302, "Suscripciones" to 6),
            debtMinimums = d(174),
        )
        assertNotNull(r.note)
        assertNotNull(r.lines.firstOrNull { it.id == "Salir" })
        assertNotNull(r.lines.firstOrNull { it.id == "Comida" })
        assertNotNull(r.lines.firstOrNull { it.id == "Educación" })
        assertNotNull(r.lines.firstOrNull { it.id == "_savings" })
    }

    @Test
    fun testTightMonthGetsAStepByStepPlan() {
        val fixed = fixed("Vivienda" to 650, "Servicios" to 127, "Otro" to 302, "Suscripciones" to 6)
        val r = BudgetRecommender.recommend(income = d(1300), fixedByCategory = fixed, debtMinimums = d(174))
        val plan = BudgetBalancePlan.make(recommendation = r, fixedByCategory = fixed, debtMinimums = d(174), debtsWithoutMinimum = 2)
        assertNotNull(plan)
        assertTrue((plan?.gap ?: BigDecimal.ZERO).signum() > 0)
        assertEquals(BudgetBalancePlan.Action.DEBTS, plan?.steps?.firstOrNull()?.action)  // primero, la cifra real
        assertTrue(plan?.steps?.any { it.emoji == "💳" } == true)                        // deudas
        assertEquals("🐷", plan?.steps?.lastOrNull()?.emoji)                              // y ahorro automático
    }

    @Test
    fun testHealthyBudgetHasNoPlan() {
        val r = BudgetRecommender.recommend(income = d(1500))
        assertNull(BudgetBalancePlan.make(recommendation = r, fixedByCategory = emptyMap(), debtMinimums = BigDecimal.ZERO, debtsWithoutMinimum = 0))
    }

    @Test
    fun testHighBasicsKeepSomeSavings() {
        val r = BudgetRecommender.recommend(income = d(800), fixedByCategory = fixed("Vivienda" to 450, "Servicios" to 90), debtMinimums = d(60))
        assertTrue((r.lines.firstOrNull { it.id == "_savings" }?.amount ?: BigDecimal.ZERO).signum() > 0)
        assertNotNull(r.note) // básicos sobre el 60 %
    }

    @Test
    fun testCustomCategoryGroups() {
        assertEquals(Group.EDUCATION, BudgetRecommender.group("Curso de inglés"))
        assertEquals(Group.LUXURIES, BudgetRecommender.group("Facebook ads")) // no es «book»
        assertEquals(Group.BASICS, BudgetRecommender.group("Colegio"))
        assertNull(BudgetRecommender.group("Ahorros viaje"))
        assertEquals(Group.BASICS, BudgetRecommender.group("Otro"))
    }

    // MARK: - Consejos

    private fun budget(category: String, limit: Int): Budget = Budget(
        id = UUID.randomUUID().toString(), userId = UUID.randomUUID().toString(), category = category,
        period = BudgetPeriod.MONTHLY, limitAmount = d(limit), color = null,
        createdAt = Instant.now(), updatedAt = Instant.now(),
    )

    @Test
    fun testRaisingSuggestsLoweringAnotherWithoutZeroingIt() {
        val plan = BudgetPlanContext(income = d(1000), fixedByCategory = emptyMap(), debtMinimums = BigDecimal.ZERO)
        val advice = BudgetAdvisor.advice(
            category = "Salir", period = BudgetPeriod.MONTHLY, oldLimit = d(20), newLimit = d(200),
            others = listOf(budget("Comida", 30)), plan = plan,
        )
        assertEquals(BudgetAdvice.Tone.CAUTION, advice?.tone)
        if (advice != null && advice.lowerBudgetId != null) {
            assertTrue(advice.lowerBy < d(30)) // Comida no queda en cero
            assertTrue(advice.lowerBy.signum() > 0)
        }
    }

    @Test
    fun testLoweringPushesSavings() {
        val plan = BudgetPlanContext(income = d(1000), fixedByCategory = emptyMap(), debtMinimums = BigDecimal.ZERO)
        val advice = BudgetAdvisor.advice(
            category = "Salir", period = BudgetPeriod.MONTHLY, oldLimit = d(100), newLimit = d(50),
            others = emptyList(), plan = plan,
        )
        assertEquals(BudgetAdvice.Tone.SAVE, advice?.tone)
    }

    @Test
    fun testAdviceCountsDebtsAndFixedPayments() {
        // Alquiler fijo de 650 sin presupuesto + 80 de mínimos: un súper de
        // 180 ya pasa el 60 % de 1500, y no se sugiere bajar el alquiler.
        val plan = BudgetPlanContext(income = d(1500), fixedByCategory = fixed("Vivienda" to 650), debtMinimums = d(80))
        val advice = BudgetAdvisor.advice(
            category = "Supermercado", period = BudgetPeriod.MONTHLY, oldLimit = BigDecimal.ZERO, newLimit = d(180),
            others = emptyList(), plan = plan,
        )
        assertEquals(BudgetAdvice.Tone.CAUTION, advice?.tone)
        assertNull(advice?.lowerBudgetId)
    }
}
