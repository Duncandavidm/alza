package app.monavi.data.model

import app.monavi.core.SpanishDates
import app.monavi.core.i18n.AppLanguage
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

// Logica pura de MonAvi/Core/AccountTransfers.swift (las escrituras estan
// en AccountsRepository).

/**
 * Fecha de disponibilidad de una cuenta de ahorro. Se guarda como
 * "yyyy-MM-dd" y se compara por dia del calendario LOCAL (a diferencia de
 * InvoiceDateFormat, que usa UTC).
 */
object SavingsAvailability {
    fun date(value: String?): LocalDate? {
        value ?: return null
        val parts = value.split("-").mapNotNull { it.toIntOrNull() }
        if (parts.size != 3) return null
        return runCatching { LocalDate.of(parts[0], parts[1], parts[2]) }.getOrNull()
    }

    fun string(date: LocalDate): String = String.format(Locale.US, "%04d-%02d-%02d", date.year, date.monthValue, date.dayOfMonth)

    fun string(date: Instant, zone: ZoneId = ZoneId.systemDefault()): String = string(date.atZone(zone).toLocalDate())

    /** Todavia bloqueada (la fecha es despues de hoy). */
    fun isLocked(account: Account, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val date = date(account.availableOn) ?: return false
        return date.isAfter(now.atZone(zone).toLocalDate())
    }

    /** Llego (o ya paso) el dia y todavia tiene dinero: "¿Ya está disponible tu dinero?". */
    fun isDue(account: Account, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (account.balance.signum() <= 0) return false
        val date = date(account.availableOn) ?: return false
        return !date.isAfter(now.atZone(zone).toLocalDate())
    }

    /** "1 de diciembre de 2026" (o "1 de diciembre" si es este año), en el idioma de la app. */
    fun label(
        value: String?,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String? {
        val date = date(value) ?: return null
        val sameYear = date.year == now.atZone(zone).year
        val dayMonth = SpanishDates.dayMonth(date.atStartOfDay(zone).toInstant(), zone)
        if (sameYear) return dayMonth
        return if (AppLanguage.current == AppLanguage.ENGLISH) "$dayMonth, ${date.year}" else "$dayMonth de ${date.year}"
    }

    /** Fecha sugerida para un ahorro bloqueado: el 1 de diciembre (de este año o del siguiente). */
    fun suggestedDate(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): LocalDate {
        val today = now.atZone(zone)
        val thisYear = LocalDate.of(today.year, 12, 1)
        return if (thisYear.atStartOfDay(zone).toInstant().isAfter(now)) thisYear else thisYear.plusYears(1)
    }
}

/**
 * "Ajustar saldo": lo que se guarda en `accounts.balance` a partir de lo
 * que se ve. En una tarjeta se escribe lo que se debe y se guarda en negativo.
 */
object AccountBalanceAdjustment {
    fun storedBalance(entered: BigDecimal, type: AccountType): BigDecimal =
        if (type == AccountType.CREDIT_CARD) entered.abs().negate() else entered
}
