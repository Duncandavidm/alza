package app.monavi.core

import app.monavi.core.notifications.NotificationManager
import app.monavi.core.onboarding.OnboardingForm
import app.monavi.core.onboarding.PayFrequency
import app.monavi.data.model.MonAviJson
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewRecurringTransaction
import app.monavi.data.model.NewRecurringTransactionSerializer
import app.monavi.data.model.RecurrenceFrequency
import app.monavi.data.model.RecurringTransaction
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * Frecuencia de pago (1.0.2): mensual / semanal / diaria en recurrentes, y
 * quincenal en el onboarding como dos recurrentes mensuales.
 */
class RecurringFrequencyTests {
    private val calendar = MonAviCalendar(PANAMA, firstWeekday = 1)

    private fun date(year: Int, month: Int, day: Int, hour: Int = 12): Instant = calendar.date(year, month, day, hour)

    private fun decode(extra: String): RecurringTransaction {
        val json = """
        {
          "id": "00000000-0000-0000-0000-000000000001",
          "user_id": "00000000-0000-0000-0000-000000000002",
          "account_id": "00000000-0000-0000-0000-000000000003",
          "name": "Salario",
          "amount": 500,
          "movement_type": "ingreso",
          "category": null,
          "day_of_month": 15,
          "active": true,
          "last_logged_on": null,
          "created_at": "2026-11-01T00:00:00Z",
          "updated_at": "2026-11-01T00:00:00Z"$extra
        }
        """
        return MonAviJson.decodeFromString(RecurringTransaction.serializer(), json)
    }

    private fun RecurringTransaction.withDay(day: Int): RecurringTransaction = copy(dayOfMonth = day)

    // MARK: - Decodificacion

    @Test
    fun testRowWithoutFrequencyColumnIsMonthly() {
        val item = decode("")
        assertEquals(RecurrenceFrequency.MONTHLY, item.frequency)
        assertNull(item.weekday)
        assertEquals("día 15", item.scheduleDescription)
    }

    @Test
    fun testUnknownFrequencyFallsBackToMonthly() {
        val item = decode(""", "frequency": "yearly"""")
        assertEquals(RecurrenceFrequency.MONTHLY, item.frequency)
    }

    @Test
    fun testWeeklyDecodes() {
        val item = decode(""", "frequency": "weekly", "weekday": 6""")
        assertEquals(RecurrenceFrequency.WEEKLY, item.frequency)
        assertEquals(6, item.weekday)
        assertEquals("cada viernes", item.scheduleDescription)
    }

    // MARK: - isDueToday

    @Test
    fun testWeeklyDueOnItsWeekdayOnly() {
        val item = decode(""", "frequency": "weekly", "weekday": 6""")
        // 2026-11-20 es viernes; 2026-11-22 es domingo.
        assertTrue(item.isDueToday(calendar = calendar, today = date(2026, 11, 20)))
        assertFalse(item.isDueToday(calendar = calendar, today = date(2026, 11, 22)))
    }

    @Test
    fun testWeeklyLoggedThisWeekIsNotDue() {
        var item = decode(""", "frequency": "weekly", "weekday": 6""")
        item = item.copy(lastLoggedOn = date(2026, 11, 20, hour = 8))
        assertFalse(item.isDueToday(calendar = calendar, today = date(2026, 11, 20)))
        // La semana siguiente vuelve a tocar.
        assertTrue(item.isDueToday(calendar = calendar, today = date(2026, 11, 27)))
    }

    @Test
    fun testDailyDueEveryDayUntilLoggedToday() {
        var item = decode(""", "frequency": "daily"""")
        assertTrue(item.isDueToday(calendar = calendar, today = date(2026, 11, 22)))
        item = item.copy(lastLoggedOn = date(2026, 11, 22, hour = 8))
        assertFalse(item.isDueToday(calendar = calendar, today = date(2026, 11, 22)))
        assertTrue(item.isDueToday(calendar = calendar, today = date(2026, 11, 23)))
    }

    @Test
    fun testMonthlyDay30IsDueOnLastDayOfFebruary() {
        val item = decode("").withDay(30)
        // 2027-02-28 es el ultimo dia de febrero.
        assertTrue(item.isDueToday(calendar = calendar, today = date(2027, 2, 28)))
        assertFalse(item.isDueToday(calendar = calendar, today = date(2027, 2, 27)))
        assertTrue(item.isDueToday(calendar = calendar, today = date(2026, 11, 30)))
    }

    // MARK: - nextOccurrenceOfWeekday(weekday:)

    @Test
    fun testNextWeekdayIsTodayWhenItMatches() {
        val next = NotificationManager.nextOccurrenceOfWeekday(weekday = 6, now = date(2026, 11, 20), calendar = calendar)
        assertEquals(calendar.startOfDay(date(2026, 11, 20)), next)
    }

    @Test
    fun testNextWeekdayLaterThisWeek() {
        // Domingo 22 → proximo viernes 27.
        val next = NotificationManager.nextOccurrenceOfWeekday(weekday = 6, now = date(2026, 11, 22), calendar = calendar)
        assertEquals(calendar.startOfDay(date(2026, 11, 27)), next)
    }

    // MARK: - Onboarding

    private fun uuid() = UUID.randomUUID().toString()

    @Test
    fun testBiweeklyCreatesTwoMonthlyRowsSorted() {
        val viewModel = OnboardingForm()
        viewModel.fixedIncomeFrequency = PayFrequency.BIWEEKLY
        viewModel.fixedIncomeDay = 30 // el orden no importa
        viewModel.fixedIncomeSecondDay = 15
        val rows = viewModel.fixedIncomeRecurrences(userId = uuid(), accountId = uuid(), amount = d(400))
        assertEquals(listOf(15, 30), rows.map { it.dayOfMonth })
        assertEquals(listOf(RecurrenceFrequency.MONTHLY, RecurrenceFrequency.MONTHLY), rows.map { it.frequency })
        rows.forEach { assertDec(400, it.amount) }
        assertEquals(2, rows.size)
    }

    @Test
    fun testBiweeklySameDayCollapsesToOne() {
        val viewModel = OnboardingForm()
        viewModel.fixedIncomeFrequency = PayFrequency.BIWEEKLY
        viewModel.fixedIncomeDay = 15
        viewModel.fixedIncomeSecondDay = 15
        val rows = viewModel.fixedIncomeRecurrences(userId = uuid(), accountId = uuid(), amount = d(400))
        assertEquals(1, rows.size)
    }

    @Test
    fun testWeeklyAndDailyRows() {
        val viewModel = OnboardingForm()
        viewModel.fixedIncomeFrequency = PayFrequency.WEEKLY
        viewModel.fixedIncomeWeekday = 6
        val weekly = viewModel.fixedIncomeRecurrences(userId = uuid(), accountId = uuid(), amount = d(100))
        assertEquals(1, weekly.size)
        assertEquals(RecurrenceFrequency.WEEKLY, weekly.firstOrNull()?.frequency)
        assertEquals(6, weekly.firstOrNull()?.weekday)

        viewModel.fixedIncomeFrequency = PayFrequency.DAILY
        val daily = viewModel.fixedIncomeRecurrences(userId = uuid(), accountId = uuid(), amount = d(20))
        assertEquals(RecurrenceFrequency.DAILY, daily.firstOrNull()?.frequency)
        assertNull(daily.firstOrNull()?.weekday)
    }

    @Test
    fun testEncodingSendsWeekdayOnlyForWeekly() {
        val monthly = NewRecurringTransaction(
            userId = uuid(), accountId = uuid(), name = "x", amount = BigDecimal.ONE,
            movementType = MovementType.INGRESO, category = null, dayOfMonth = 1,
        )
        val monthlyJSON: JsonObject = MonAviJson.encodeToJsonElement(NewRecurringTransactionSerializer, monthly).jsonObject
        assertEquals("monthly", monthlyJSON["frequency"]?.jsonPrimitive?.content)
        assertNull(monthlyJSON["weekday"])

        val weekly = NewRecurringTransaction(
            userId = uuid(), accountId = uuid(), name = "x", amount = BigDecimal.ONE,
            movementType = MovementType.INGRESO, category = null, dayOfMonth = 1,
            frequency = RecurrenceFrequency.WEEKLY, weekday = 3,
        )
        val weeklyJSON = MonAviJson.encodeToJsonElement(NewRecurringTransactionSerializer, weekly).jsonObject
        assertEquals("weekly", weeklyJSON["frequency"]?.jsonPrimitive?.content)
        assertEquals(3, weeklyJSON["weekday"]?.jsonPrimitive?.int)
    }
}
