package app.monavi.core

import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import java.time.Instant

// Port de MonAvi/Core/CreditCards.swift

/**
 * Recuerda en este telefono que pago de tarjeta/deuda ya se registro en el
 * mes, para no volver a pedirlo.
 */
object CardPaymentTracker {
    private fun key(debtId: String, date: Instant, calendar: MonAviCalendar): String {
        val day = calendar.localDate(date)
        return "monavi.cardPaid.${debtId.uppercase()}.${day.year}-${day.monthValue}"
    }

    fun markPaid(debtId: String, on: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current, store: KeyValueStore = MonAviStores.standard) {
        store.putBoolean(key(debtId, on, calendar), true)
    }

    /** Pagado para el vencimiento `due`: en el mes del vencimiento o en los ~10 dias antes. */
    fun isPaid(debtId: String, due: Instant, calendar: MonAviCalendar = MonAviCalendar.current, store: KeyValueStore = MonAviStores.standard): Boolean {
        if (store.getBoolean(key(debtId, due, calendar)) == true) return true
        if (calendar.day(due) <= 10) {
            val previous = calendar.addMonths(due, -1)
            return store.getBoolean(key(debtId, previous, calendar)) == true
        }
        return false
    }
}

/** Fechas de pago de tarjetas y prestamos. */
object CreditCardSchedule {
    /** Proximo vencimiento (hoy cuenta) para un dia de pago 1-31; en meses cortos, el ultimo dia. */
    fun nextDueDate(paymentDay: Int, now: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current): Instant? {
        val today = calendar.localDate(now)
        for (offset in 0..1) {
            val month = today.plusMonths(offset.toLong())
            val date = month.withDayOfMonth(minOf(maxOf(paymentDay, 1), month.lengthOfMonth()))
            if (!date.isBefore(today)) return calendar.startOfDay(date)
        }
        return null
    }

    fun daysUntil(date: Instant, now: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current): Int =
        calendar.daysBetween(now, date)

    data class Upcoming(val debt: Debt, val due: Instant) {
        val id: String get() = debt.id
    }

    /** Deudas con pago pendiente que vence en los proximos `withinDays` dias (hoy incluido). */
    fun upcoming(
        debts: List<Debt>,
        withinDays: Int = 5,
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
        store: KeyValueStore = MonAviStores.standard,
    ): List<Upcoming> = debts.mapNotNull { debt ->
        val day = debt.paymentDay ?: return@mapNotNull null
        if (debt.status == DebtStatus.PAID_OFF || debt.balance.signum() <= 0) return@mapNotNull null
        val due = nextDueDate(day, now, calendar) ?: return@mapNotNull null
        if (daysUntil(due, now, calendar) > withinDays) return@mapNotNull null
        if (CardPaymentTracker.isPaid(debt.id, due, calendar, store)) return@mapNotNull null
        Upcoming(debt, due)
    }.sortedBy { it.due }
}
