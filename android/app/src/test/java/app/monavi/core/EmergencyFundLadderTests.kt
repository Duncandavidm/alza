package app.monavi.core

import app.monavi.core.savings.EmergencyFundLadder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** «Fondo de emergencia por escalones» (1.1.5): $500, luego 1, 3 y 6 meses de gastos. */
class EmergencyFundLadderTests {
    @Before
    fun setUp() = resetCountry(AppCountry.PANAMA)

    private fun amounts(steps: List<EmergencyFundLadder.Step>) = steps.map { it.amount.stripTrailingZeros().toPlainString() }

    @Test
    fun testFourStepsWithRoundAmounts() {
        val steps = EmergencyFundLadder.steps(monthlySpending = d("1453.27"))
        assertEquals(listOf("500", "1460", "4360", "8720"), amounts(steps))
        assertEquals(listOf(1, 2, 3, 4), steps.map { it.number })
    }

    @Test
    fun testWithoutSpendingOnlyTheStarter() {
        val steps = EmergencyFundLadder.steps(monthlySpending = d(0))
        assertEquals(listOf("500"), amounts(steps))
    }

    @Test
    fun testSkipsStepsThatDoNotGrow() {
        // Un mes de gastos ($300) es menos que el primer colchón: se salta.
        val steps = EmergencyFundLadder.steps(monthlySpending = d(300))
        assertEquals(listOf("500", "900", "1800"), amounts(steps))
        assertEquals(listOf(1, 2, 3), steps.map { it.number })
    }

    @Test
    fun testCurrentStepAndCompleted() {
        val steps = EmergencyFundLadder.steps(monthlySpending = d(1_000))
        assertDec(500, EmergencyFundLadder.currentStep(saved = d(0), steps = steps)?.amount)
        assertDec(1_000, EmergencyFundLadder.currentStep(saved = d(500), steps = steps)?.amount)
        assertEquals(1, EmergencyFundLadder.completedCount(saved = d(500), steps = steps))
        assertEquals(3, EmergencyFundLadder.completedCount(saved = d(3_500), steps = steps))
        assertNull(EmergencyFundLadder.currentStep(saved = d(6_000), steps = steps))
    }

    @Test
    fun testRoundUp() {
        assertDec(1_460, EmergencyFundLadder.roundUp(d("1453.27"), d(10)))
        assertDec(1_460, EmergencyFundLadder.roundUp(d(1_460), d(10)))
        assertDec(1_250_000, EmergencyFundLadder.roundUp(d(1_210_000), d(50_000)))
    }

    @Test
    fun testColombiaStarter() {
        AppCountry.current = AppCountry.COLOMBIA
        val steps = EmergencyFundLadder.steps(monthlySpending = d(1_210_000))
        assertEquals(listOf("2000000", "3650000", "7300000"), amounts(steps))
    }
}
