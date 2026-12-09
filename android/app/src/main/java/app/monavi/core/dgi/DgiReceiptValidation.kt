package app.monavi.core.dgi

import app.monavi.core.L
import app.monavi.core.MonAviCalendar
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit

// Port de MonAvi/Core/DGI/DgiReceiptValidation.swift

/**
 * Frescura de una factura escaneada (1.0.6):
 * - Mes en curso: siempre; 0-3 dias = cashback completo, 4-7 = mitad, 8+ = un cuarto.
 * - Mes anterior: solo los 3 primeros dias del mes, sin cashback.
 * - Mas vieja: no se registra.
 */
object DgiReceiptValidation {
    const val FULL_CASHBACK_DAYS = 3
    const val HALF_CASHBACK_DAYS = 7
    const val PREVIOUS_MONTH_GRACE_DAYS = 3

    enum class CashbackTier(val multiplier: Double) {
        FULL(1.0),
        HALF(0.5),
        QUARTER(0.25),
        /** Factura del mes anterior: se registra el gasto, sin cashback. */
        NONE(0.0),
    }

    sealed class FreshnessResult {
        data class Ok(val tier: CashbackTier) : FreshnessResult()
        data object Future : FreshnessResult()
        data object TooOld : FreshnessResult()
        data object InvalidDate : FreshnessResult()
    }

    private val FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)

    /** `fechaISO` = "yyyy-MM-dd", leida como dia calendario en la zona del calendario. */
    fun checkFreshness(fechaISO: String, now: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current): FreshnessResult {
        val fecha = runCatching { LocalDate.parse(fechaISO, FORMAT) }.getOrNull() ?: return FreshnessResult.InvalidDate
        val today = calendar.localDate(now)
        val days = ChronoUnit.DAYS.between(fecha, today)
        if (days < 0) return FreshnessResult.Future

        if (fecha.year == today.year && fecha.monthValue == today.monthValue) {
            if (days <= FULL_CASHBACK_DAYS) return FreshnessResult.Ok(CashbackTier.FULL)
            if (days <= HALF_CASHBACK_DAYS) return FreshnessResult.Ok(CashbackTier.HALF)
            return FreshnessResult.Ok(CashbackTier.QUARTER)
        }
        val monthsApart = (today.year - fecha.year) * 12 + (today.monthValue - fecha.monthValue)
        if (monthsApart == 1 && today.dayOfMonth <= PREVIOUS_MONTH_GRACE_DAYS) return FreshnessResult.Ok(CashbackTier.NONE)
        return FreshnessResult.TooOld
    }

    /** Texto para la revision cuando el cashback no es completo. */
    fun tierMessage(tier: CashbackTier): String? = when (tier) {
        CashbackTier.FULL -> null
        CashbackTier.HALF -> L(
            "Registraste esta factura entre %@ y %@ días después de la compra: ganas la mitad del cashback. Regístrala el mismo día para ganarlo completo.",
            "${FULL_CASHBACK_DAYS + 1}", "$HALF_CASHBACK_DAYS",
        )
        CashbackTier.QUARTER -> L(
            "Registraste esta factura más de %@ días después de la compra: ganas un cuarto del cashback. Regístrala el mismo día para ganarlo completo.",
            "$HALF_CASHBACK_DAYS",
        )
        CashbackTier.NONE -> L("Esta factura es del mes pasado: se registra el gasto en su fecha, pero ya no gana cashback.")
    }
}
