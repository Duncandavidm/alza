package app.monavi.core

import app.monavi.data.model.Budget
import app.monavi.data.model.BudgetPeriod
import app.monavi.data.model.BudgetProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** Rango del periodo y el semaforo de progreso — ambos puros. */
class BudgetTests {
    // Panama no tiene horario de verano; la semana empieza el lunes (firstWeekday = 2).
    private val calendar = MonAviCalendar(PANAMA, firstWeekday = 2)

    private fun date(year: Int, month: Int, day: Int, hour: Int = 12): Instant = calendar.date(year, month, day, hour)

    @Test
    fun testMonthlyRangeIsCalendarMonth() {
        val (start, end) = BudgetPeriod.MONTHLY.currentRange(containing = date(2026, 11, 15), calendar = calendar)
        assertEquals(date(2026, 11, 1, hour = 0), start)
        assertEquals(date(2026, 12, 1, hour = 0), end)
    }

    @Test
    fun testWeeklyRangeSpansSevenDaysAndContainsDate() {
        val d = date(2026, 11, 15)
        val (start, end) = BudgetPeriod.WEEKLY.currentRange(containing = d, calendar = calendar)
        assertEquals(7L * 24 * 3600, Duration.between(start, end).seconds) // Panama no tiene DST
        assertTrue(start <= d)
        assertTrue(d < end)
        // El inicio cae a medianoche del primer dia de la semana (lunes).
        assertEquals(2, calendar.weekday(start))
    }

    private fun progress(spent: Int, limit: Int): BudgetProgress = BudgetProgress(
        budget = Budget(
            id = UUID.randomUUID().toString(), userId = UUID.randomUUID().toString(), category = "Comida",
            period = BudgetPeriod.MONTHLY, limitAmount = BigDecimal(limit), color = null,
            createdAt = Instant.now(), updatedAt = Instant.now(),
        ),
        spent = BigDecimal(spent),
    )

    @Test
    fun testRatioAndZeroLimit() {
        assertEquals(0.25, progress(50, 200).ratio, 0.0001)
        assertEquals(0.0, progress(10, 0).ratio, 0.0) // no se divide por cero
    }

    @Test
    fun testStatusThresholds() {
        assertEquals(BudgetProgress.Status.ON_TRACK, progress(50, 200).status) // 0.25
        assertEquals(BudgetProgress.Status.WARNING, progress(160, 200).status) // 0.80
        assertEquals(BudgetProgress.Status.WARNING, progress(199, 200).status) // 0.995
        assertEquals(BudgetProgress.Status.OVER, progress(200, 200).status) // 1.0
        assertEquals(BudgetProgress.Status.OVER, progress(250, 200).status) // 1.25
    }
}
