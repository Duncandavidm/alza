package app.monavi.core

import app.monavi.data.model.SavingsGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/** Propiedades calculadas de SavingsGoal: la cuota mensual se recalcula siempre, no se guarda. */
class SavingsGoalTests {
    private fun goal(target: Int, current: Int, targetDate: String): SavingsGoal = SavingsGoal(
        id = UUID.randomUUID().toString(),
        userId = UUID.randomUUID().toString(),
        name = "Meta",
        emoji = "🎯",
        targetAmount = BigDecimal(target),
        targetDate = targetDate,
        currentAmount = BigDecimal(current),
        accountId = null,
        createdAt = Instant.now(),
        updatedAt = Instant.now(),
    )

    @Test
    fun testRemainingAmountClampsAtZero() {
        assertDec(700, goal(1000, 300, "2099-01-01").remainingAmount)
        assertDec(0, goal(1000, 1200, "2099-01-01").remainingAmount)
    }

    @Test
    fun testProgressIsClamped() {
        assertEquals(0.25, goal(1000, 250, "2099-01-01").progress, 0.0001)
        assertEquals(1.0, goal(1000, 5000, "2099-01-01").progress, 0.0)
        // Sin monto objetivo no se divide por cero.
        assertEquals(0.0, goal(0, 100, "2099-01-01").progress, 0.0)
    }

    @Test
    fun testIsAchieved() {
        assertTrue(goal(1000, 1000, "2099-01-01").isAchieved)
        assertFalse(goal(1000, 999, "2099-01-01").isAchieved)
    }

    // Meta cumplida: no pide aportar nada mas.
    @Test
    fun testAchievedNeedsNoContribution() {
        assertDec(0, goal(1000, 1000, "2099-01-01").monthlyContributionNeeded())
    }

    // Fecha ya vencida: monthsRemaining cae a 1 y la cuota es todo lo que falta.
    @Test
    fun testPastDateAsksForFullRemaining() {
        val g = goal(1000, 400, "2020-01-01")
        assertEquals(1, g.monthsRemaining())
        assertDec(600, g.monthlyContributionNeeded())
        assertTrue(g.isPastDue())
    }

    // monthsRemaining nunca baja de 1, y una fecha lejana reparte la cuota.
    @Test
    fun testFutureDateSpreadsContribution() {
        val g = goal(1200, 0, "2099-01-01")
        assertTrue(g.monthsRemaining() >= 1)
        assertTrue(g.monthlyContributionNeeded() > BigDecimal.ZERO)
        assertTrue(g.monthlyContributionNeeded() < BigDecimal(1200))
    }
}
