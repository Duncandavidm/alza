package app.monavi.core

import app.monavi.core.debts.DebtPayoffPlanner
import app.monavi.data.model.DebtPayoffStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.util.UUID

/** «Tu fecha de libertad» (1.1.5): cuándo se termina cada deuda, todas juntas, y cuánto cambia pagando extra. */
class DebtPayoffPlannerTests {
    private fun item(name: String, balance: BigDecimal, rate: BigDecimal = BigDecimal.ZERO, payment: BigDecimal): DebtPayoffPlanner.Item =
        DebtPayoffPlanner.Item(id = UUID.randomUUID().toString(), name = name, balance = balance, monthlyRate = rate, payment = payment)

    @Test
    fun testNoInterestIsSimpleDivision() {
        val result = DebtPayoffPlanner.simulate(listOf(item("Préstamo", d(1000), payment = d(100))), strategy = DebtPayoffStrategy.AVALANCHE)
        assertEquals(10, result.months)
        assertDec(0, result.totalInterest)
    }

    @Test
    fun testInterestAddsMonths() {
        val result = DebtPayoffPlanner.simulate(listOf(item("Visa", d(1000), rate = d(2), payment = d(100))), strategy = DebtPayoffStrategy.AVALANCHE)
        assertEquals(12, result.months)
        assertTrue(result.totalInterest > BigDecimal(100))
        assertTrue(result.totalInterest < BigDecimal(150))
    }

    @Test
    fun testPaymentBelowInterestNeverEnds() {
        val result = DebtPayoffPlanner.simulate(listOf(item("Tarjeta", d(1000), rate = d(5), payment = d(40))), strategy = DebtPayoffStrategy.AVALANCHE)
        assertNull(result.months)
        assertFalse(result.debtFree)
        assertTrue(result.monthsByDebt.isEmpty())
    }

    @Test
    fun testFreedPaymentRollsToTheNextDebt() {
        val small = item("Celular", d(300), payment = d(100))
        val big = item("Préstamo", d(1000), payment = d(100))
        val result = DebtPayoffPlanner.simulate(listOf(big, small), strategy = DebtPayoffStrategy.SNOWBALL)
        assertEquals(3, result.monthsByDebt[small.id])
        // Desde el mes 4 el préstamo recibe 200 al mes.
        assertEquals(7, result.monthsByDebt[big.id])
        assertEquals(7, result.months)
    }

    @Test
    fun testStrategiesOrderDifferently() {
        val small = item("Celular", d(300), rate = d(1), payment = d(30))
        val expensive = item("Tarjeta", d(2000), rate = d("3.5"), payment = d(80))
        assertEquals(expensive.id, DebtPayoffPlanner.order(listOf(small, expensive), DebtPayoffStrategy.AVALANCHE).first().id)
        assertEquals(small.id, DebtPayoffPlanner.order(listOf(small, expensive), DebtPayoffStrategy.SNOWBALL).first().id)
        // Avalancha paga menos intereses que bola de nieve.
        val avalanche = DebtPayoffPlanner.simulate(listOf(small, expensive), extra = d(100), strategy = DebtPayoffStrategy.AVALANCHE)
        val snowball = DebtPayoffPlanner.simulate(listOf(small, expensive), extra = d(100), strategy = DebtPayoffStrategy.SNOWBALL)
        assertTrue(avalanche.totalInterest <= snowball.totalInterest)
    }

    @Test
    fun testExtraPaymentEndsSoonerAndSavesInterest() {
        val comparison = DebtPayoffPlanner.compare(listOf(item("Visa", d(3000), rate = d("2.5"), payment = d(120))), extra = d(50), strategy = DebtPayoffStrategy.AVALANCHE)
        assertTrue((comparison.monthsSooner ?: 0) > 0)
        assertTrue(comparison.interestSaved > BigDecimal.ZERO)
    }

    @Test
    fun testExtraCanRescueADebtThatNeverEnds() {
        val comparison = DebtPayoffPlanner.compare(listOf(item("Tarjeta", d(1000), rate = d(5), payment = d(40))), extra = d(50), strategy = DebtPayoffStrategy.AVALANCHE)
        assertNull(comparison.base.months)
        assertNotNull(comparison.withExtra.months)
        assertNull(comparison.monthsSooner)
    }

    @Test
    fun testDurationText() {
        assertEquals("1 mes", DebtPayoffPlanner.durationText(1))
        assertEquals("1 año", DebtPayoffPlanner.durationText(12))
        assertEquals("2 años y 3 meses", DebtPayoffPlanner.durationText(27))
    }
}
