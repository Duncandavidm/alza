package app.monavi.core

import app.monavi.core.notifications.NotificationManager
import app.monavi.core.notifications.NotificationManager.Presentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.UUID

class NotificationManagerTests {
    private val calendar = MonAviCalendar(PANAMA, firstWeekday = 1)

    private fun date(year: Int, month: Int, day: Int, hour: Int = 12): Instant = calendar.date(year, month, day, hour)

    @Test
    fun testOccurrenceLaterThisMonth() {
        val next = NotificationManager.nextOccurrenceOfDay(dayOfMonth = 20, now = date(2026, 11, 6), calendar = calendar)
        assertEquals(date(2026, 11, 20, hour = 0), next)
    }

    @Test
    fun testOccurrenceTodayCountsAsThisMonth() {
        val next = NotificationManager.nextOccurrenceOfDay(dayOfMonth = 6, now = date(2026, 11, 6), calendar = calendar)
        assertEquals(date(2026, 11, 6, hour = 0), next)
    }

    @Test
    fun testPassedDayMovesToNextMonth() {
        val next = NotificationManager.nextOccurrenceOfDay(dayOfMonth = 2, now = date(2026, 11, 6), calendar = calendar)
        assertEquals(date(2026, 12, 2, hour = 0), next)
    }

    @Test
    fun testDay31InShortMonthFallsOnLastDay() {
        // Noviembre tiene 30 dias: "el 31" cae el 30, no el 1 de diciembre.
        val next = NotificationManager.nextOccurrenceOfDay(dayOfMonth = 31, now = date(2026, 11, 6), calendar = calendar)
        assertEquals(date(2026, 11, 30, hour = 0), next)

        // Febrero 2027 (28 dias), pedido despues del 31 de enero.
        val february = NotificationManager.nextOccurrenceOfDay(dayOfMonth = 31, now = date(2027, 2, 1), calendar = calendar)
        assertEquals(date(2027, 2, 28, hour = 0), february)
    }

    /** El peor caso de lo que programamos a la vez debe quedar por debajo de 64. */
    @Test
    fun testWorstCaseStaysUnderSystemLimit() {
        assertEquals(62, NotificationManager.worstCaseScheduledCount)
        assertTrue(NotificationManager.worstCaseScheduledCount <= 62)
        assertTrue(NotificationManager.worstCaseScheduledCount < 64)
    }

    @Test
    fun testDailyLogTimeClamp() {
        assertEquals(450, NotificationManager.clampedDailyLogMinutes(7 * 60 + 30))
        assertEquals(0, NotificationManager.clampedDailyLogMinutes(0))
        assertEquals(1439, NotificationManager.clampedDailyLogMinutes(1439))
        assertEquals(NotificationManager.defaultDailyLogMinutes, NotificationManager.clampedDailyLogMinutes(1440))
        assertEquals(NotificationManager.defaultDailyLogMinutes, NotificationManager.clampedDailyLogMinutes(-5))
    }

    /** Con la app abierta solo el aviso de prueba suena y solo el sobrante se ve como banner. */
    @Test
    fun testForegroundPresentationIsQuiet() {
        assertEquals(setOf(Presentation.BANNER, Presentation.LIST, Presentation.SOUND), NotificationManager.foregroundPresentation("test-ABC"))
        assertEquals(setOf(Presentation.BANNER, Presentation.LIST), NotificationManager.foregroundPresentation("surplus-advice-ABC"))
        for (id in listOf("recurring-123", "bill-123", "daily-log-0", "partner-card-super-2026-11-20", "push-remoto")) {
            assertEquals(id, setOf(Presentation.LIST), NotificationManager.foregroundPresentation(id))
        }
    }

    // MARK: - «Escanea la factura de este pago» (1.1.5)

    private val utc = MonAviCalendar(UTC, firstWeekday = 1)

    private fun at(day: Int, hour: Int, minute: Int = 0): Instant = utc.date(2026, 12, day, hour, minute)

    @Test
    fun testReceiptScanReminderOneHourLater() {
        assertEquals(at(9, 15, 20), NotificationManager.receiptScanFireDate(paidAt = at(9, 14, 20), calendar = utc))
    }

    @Test
    fun testReceiptScanReminderWaitsForMorning() {
        // Pagó a las 21:30: a las 22:30 no se avisa, mañana a las 8:30.
        assertEquals(at(10, 8, 30), NotificationManager.receiptScanFireDate(paidAt = at(9, 21, 30), calendar = utc))
        // Pagó a la 1:00: a las 8:30 de ese mismo día.
        assertEquals(at(9, 8, 30), NotificationManager.receiptScanFireDate(paidAt = at(9, 1, 0), calendar = utc))
    }

    @Test
    fun testReceiptScanIdDoesNotLookLikeLegacyInvoiceReminder() {
        val id = NotificationManager.receiptScanReminderId(transactionId = UUID.randomUUID().toString())
        assertFalse(id.startsWith("invoice-"))
    }

    // MARK: - Avisos de lo borrado (cuenta reiniciada)

    @Test
    fun testStaleRemindersOfDeletedItemsAreFound() {
        // `"\(uuid)"` en Swift: en mayusculas.
        val kept = UUID.randomUUID().toString().uppercase()
        val deleted = UUID.randomUUID().toString().uppercase()
        val identifiers = listOf(
            "recurring-$kept", "recurring-due-$kept",
            "recurring-$deleted", "recurring-due-$deleted", "recurring-snooze-$deleted",
            "recurring-done-$deleted", "daily-log-0",
        )
        val stale = NotificationManager.staleIdentifiers(
            identifiers,
            prefixes = listOf("recurring-due-", "recurring-snooze-", "recurring-"),
            keeping = setOf(kept),
        )
        assertEquals(setOf("recurring-$deleted", "recurring-due-$deleted", "recurring-snooze-$deleted"), stale.toSet())
    }
}
