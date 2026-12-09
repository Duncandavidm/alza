package app.monavi.core.notifications

import app.monavi.core.MonAviCalendar
import app.monavi.core.PartnerMerchantMatcher
import app.monavi.core.swiftCount
import java.time.Instant
import java.util.Locale

// Port de las partes puras de MonAvi/Core/NotificationManager.swift
// (programar/borrar avisos con UNUserNotificationCenter queda fuera de core).

/** Reglas de los avisos locales: topes, fechas e identificadores. */
object NotificationManager {
    const val reminderLeadDaysKey = "reminderLeadDays"
    const val defaultLeadDays = 3
    /** Rango razonable para el picker de Ajustes: de 1 a 7 dias. */
    val leadDaysRange = 1..7

    // Presupuesto de avisos pendientes (iOS descarta en silencio los que pasen de 64).
    const val maxBills = 8
    const val maxCardPayments = 3
    const val maxCardStatements = 3
    const val maxReceiptScanReminders = 2
    const val remindersPerCardPayment = 2
    const val maxSuggestedRecurring = 2
    const val maxSavingsAvailability = 2
    const val maxRecurring = 8
    const val dailyLogDays = 7
    const val remindersPerBill = 3
    const val remindersPerRecurring = 2

    /** Peor caso de avisos pendientes programados a la vez (debe quedar por debajo de 64). */
    val worstCaseScheduledCount: Int
        get() = maxBills * remindersPerBill +
            maxRecurring * remindersPerRecurring +
            dailyLogDays +
            maxSuggestedRecurring +
            maxCardPayments * remindersPerCardPayment +
            maxSavingsAvailability +
            maxCardStatements +
            maxReceiptScanReminders

    const val dailyLogReminderKey = "dailyLogReminderEnabled"
    /** Hora del recordatorio diario, en minutos desde la medianoche (por defecto 8:00 p. m.). */
    const val dailyLogTimeKey = "dailyLogReminderMinutes"
    const val defaultDailyLogMinutes = 20 * 60

    /** Cualquier valor fuera de 0...1439 (dato corrupto) vuelve a las 8 p. m. */
    fun clampedDailyLogMinutes(minutes: Int): Int = if (minutes in 0 until 24 * 60) minutes else defaultDailyLogMinutes

    // MARK: - Recurrentes / sugeridos

    const val recurringExpenseCategory = "RECURRING_DUE_EXPENSE"
    const val recurringIncomeCategory = "RECURRING_DUE_INCOME"
    const val recurringConfirmAction = "RECURRING_CONFIRM"
    const val recurringSnoozeAction = "RECURRING_SNOOZE"
    const val recurringOtherAmountAction = "RECURRING_OTHER_AMOUNT"
    const val recurringIdKey = "recurringId"
    const val recurringSnoozeIntervalSeconds = 2L * 60 * 60

    fun recurringSnoozeId(id: String): String = "recurring-snooze-${id.uppercase(Locale.ROOT)}"

    fun savingsId(accountId: String): String = "savings-available-${accountId.uppercase(Locale.ROOT)}"

    const val negativeBalanceId = "guard-negative-balance"

    fun suggestedId(key: String): String = "suggested-recurring-$key"

    /**
     * Proximo momento razonable para avisar: el dia que toca, o si ese dia ya
     * paso, la proxima vez que den las 9.
     */
    fun suggestedReminderDate(due: Instant, now: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current): Instant {
        if (due > now) return due
        val todayAtNine = calendar.zoned(now).withHour(9).withMinute(0).withSecond(0).withNano(0).toInstant()
        if (todayAtNine > now) return todayAtNine
        return calendar.addDays(todayAtNine, 1)
    }

    // MARK: - «Escanea la factura de este pago» (1.1.5)

    /** No empieza con "invoice-": esos los borra removeLegacyInvoiceReminders. */
    const val receiptScanPrefix = "receipt-scan-"

    fun receiptScanReminderId(transactionId: String): String = receiptScanPrefix + transactionId.uppercase(Locale.ROOT)

    /** Una hora despues del pago. Si eso cae de noche (22:00 a 7:59), a las 8:30 de la manana. */
    fun receiptScanFireDate(paidAt: Instant, calendar: MonAviCalendar = MonAviCalendar.current): Instant {
        val candidate = paidAt.plusSeconds(3600)
        val hour = calendar.hour(candidate)
        if (!(hour >= 22 || hour < 8)) return candidate
        val morningDay = if (hour >= 22) calendar.addDays(candidate, 1) else candidate
        return calendar.zoned(morningDay).withHour(8).withMinute(30).withSecond(0).withNano(0).toInstant()
    }

    // MARK: - Presentacion con la app abierta

    enum class Presentation { BANNER, LIST, SOUND }

    /** Como se muestra un aviso que llega mientras la app esta abierta. */
    fun foregroundPresentation(identifier: String): Set<Presentation> = when {
        identifier.startsWith("test-") -> setOf(Presentation.BANNER, Presentation.LIST, Presentation.SOUND)
        identifier.startsWith("surplus-advice-") -> setOf(Presentation.BANNER, Presentation.LIST)
        // "Movimiento detectado": se ve aunque la app este abierta.
        identifier.startsWith("detected-") -> setOf(Presentation.BANNER, Presentation.LIST)
        else -> setOf(Presentation.LIST)
    }

    // MARK: - Helpers

    /**
     * La proxima fecha en que cae [dayOfMonth] (a medianoche): hoy mismo si
     * todavia no ha pasado este mes, si no el mes que viene. "El 31" cae el
     * ultimo dia en meses mas cortos.
     */
    fun nextOccurrenceOfDay(dayOfMonth: Int, now: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current): Instant? {
        val monthStart = calendar.startOfMonth(now)
        fun occurrence(start: Instant): Instant {
            val daysInMonth = calendar.daysInMonth(start)
            val day = minOf(maxOf(dayOfMonth, 1), daysInMonth)
            return calendar.addDays(start, day - 1)
        }
        val thisMonth = occurrence(monthStart)
        if (thisMonth >= calendar.startOfDay(now)) return thisMonth
        return occurrence(calendar.addMonths(monthStart, 1))
    }

    /** El proximo [weekday] (1 = domingo ... 7 = sabado): hoy mismo si hoy es ese dia. */
    fun nextOccurrenceOfWeekday(weekday: Int, now: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current): Instant? {
        val today = calendar.startOfDay(now)
        val target = minOf(maxOf(weekday, 1), 7)
        val current = calendar.weekday(today)
        val offset = (target - current + 7) % 7
        return calendar.addDays(today, offset)
    }

    private val uuidPattern = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    /**
     * Avisos programados de registros que ya no estan en la lista actual (ej.
     * "bill-lead-<id>" de una cuenta borrada). Los ids se comparan como UUID
     * (sin importar mayusculas), como `UUID(uuidString:)`.
     */
    fun staleIdentifiers(identifiers: List<String>, prefixes: List<String>, keeping: Set<String>): List<String> {
        val ordered = prefixes.sortedByDescending { it.swiftCount() }
        val kept = keeping.map { it.lowercase(Locale.ROOT) }.toSet()
        return identifiers.filter { identifier ->
            val prefix = ordered.firstOrNull { identifier.startsWith(it) } ?: return@filter false
            val id = identifier.drop(prefix.length)
            if (!uuidPattern.matches(id)) return@filter false
            id.lowercase(Locale.ROOT) !in kept
        }
    }

    /**
     * Identificador del aviso "escanea tu factura" tras pagar con tarjeta en
     * un comercio aliado: uno por comercio por dia ("partner-card-<nombre>-2026-11-07").
     */
    fun partnerCardHintId(merchant: String, date: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current): String {
        val day = String.format(Locale.US, "%04d-%02d-%02d", calendar.year(date), calendar.month(date), calendar.day(date))
        return "partner-card-${PartnerMerchantMatcher.normalized(merchant)}-$day"
    }
}
