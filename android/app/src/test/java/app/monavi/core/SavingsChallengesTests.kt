package app.monavi.core

import app.monavi.core.savings.SavingsChallengeMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

/** «Retos de ahorro» (1.1.5). */
class SavingsChallengesTests {
    private val calendar = MonAviCalendar(UTC, firstWeekday = 2)

    @Before
    fun setUp() = resetCountry(AppCountry.PANAMA)

    private fun day(month: Int, day: Int, hour: Int = 12): Instant = calendar.date(2026, month, day, hour)

    @Test
    fun testWeeks52Amounts() {
        assertDec(1, SavingsChallengeMath.weekAmount(1))
        assertDec(52, SavingsChallengeMath.weekAmount(52))
        assertDec(1_378, SavingsChallengeMath.weeks52Total)
        assertEquals(3, SavingsChallengeMath.nextWeek(done = setOf(1, 2, 4)))
        assertNull(SavingsChallengeMath.nextWeek(done = (1..52).toSet()))
    }

    @Test
    fun testWeekStreakStaysAliveUntilTheWeekEnds() {
        // Miércoles 9 de diciembre: marcó las 3 semanas anteriores, esta todavía no.
        val marks = listOf(day(11, 17), day(11, 24), day(12, 2))
        assertEquals(3, SavingsChallengeMath.weekStreak(marks = marks, now = day(12, 9), calendar = calendar))
        // Si se salta una semana, la racha vuelve a empezar.
        assertEquals(1, SavingsChallengeMath.weekStreak(marks = listOf(day(11, 17), day(12, 2)), now = day(12, 9), calendar = calendar))
        assertEquals(0, SavingsChallengeMath.weekStreak(marks = listOf(day(11, 17)), now = day(12, 9), calendar = calendar))
    }

    @Test
    fun testWeekendsWithoutSpending() {
        // Se unió el 10 de noviembre. Fines de semana: 14-15, 21-22, 28-29 nov y 5-6 dic.
        val expenses = listOf(day(11, 12), day(11, 22), day(12, 1))
        val result = SavingsChallengeMath.weekends(start = day(11, 10), expenseDates = expenses, now = day(12, 9), calendar = calendar)
        assertEquals(3, result.successes)
        assertEquals(2, result.streak)
    }

    @Test
    fun testWeekendInProgressDoesNotCount() {
        // Domingo 6 de diciembre: ese fin de semana todavía no termina.
        val result = SavingsChallengeMath.weekends(start = day(12, 1), expenseDates = listOf(), now = day(12, 6), calendar = calendar)
        assertEquals(0, result.successes)
    }

    @Test
    fun testDeliveryDetection() {
        assertTrue(SavingsChallengeMath.isDelivery(description = "Pedido PedidosYa"))
        assertTrue(SavingsChallengeMath.isDelivery(description = "Almuerzo", tags = listOf("domicilio")))
        assertFalse(SavingsChallengeMath.isDelivery(description = "Supermercado"))
    }

    @Test
    fun testDaysWithoutDeliveryRestartAfterAnOrder() {
        val start = day(11, 1)
        assertEquals(10, SavingsChallengeMath.daysWithoutDelivery(start = start, deliveryDates = listOf(), now = day(11, 11), calendar = calendar))
        assertEquals(5, SavingsChallengeMath.daysWithoutDelivery(start = start, deliveryDates = listOf(day(11, 5)), now = day(11, 11), calendar = calendar))
        // Un pedido de antes de unirse no cuenta.
        assertEquals(10, SavingsChallengeMath.daysWithoutDelivery(start = start, deliveryDates = listOf(day(10, 20)), now = day(11, 11), calendar = calendar))
    }
}
