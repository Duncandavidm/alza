package app.monavi.data.model

import app.monavi.core.MonAviCalendar
import app.monavi.core.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.MathContext
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

// Port de MonAvi/Core/Models/Budget.swift

@Serializable
enum class BudgetPeriod(val raw: String) {
    @SerialName("weekly") WEEKLY("weekly"),
    @SerialName("monthly") MONTHLY("monthly");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            WEEKLY -> tr("Semanal")
            MONTHLY -> tr("Mensual")
        }

    /**
     * Rango [inicio, fin) del periodo actual que contiene `date`, con el
     * calendario del telefono (`Calendar.current`: zona y primer dia de la
     * semana segun la region).
     */
    fun currentRange(
        containing: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): Pair<Instant, Instant> {
        val day = containing.atZone(zone).toLocalDate()
        return when (this) {
            WEEKLY -> {
                val firstDay = WeekFields.of(locale).firstDayOfWeek
                val start = day.with(TemporalAdjusters.previousOrSame(firstDay)).atStartOfDay(zone)
                start.toInstant() to start.plusDays(7).toInstant()
            }
            MONTHLY -> {
                val start = day.withDayOfMonth(1).atStartOfDay(zone)
                start.toInstant() to start.plusMonths(1).toInstant()
            }
        }
    }

    /** Igual, con un calendario explicito (zona + primer dia de la semana), como `currentRange(containing:calendar:)`. */
    fun currentRange(containing: Instant, calendar: MonAviCalendar): Pair<Instant, Instant> = when (this) {
        WEEKLY -> {
            val start = calendar.startOfWeek(containing)
            start to calendar.addDays(start, 7)
        }
        MONTHLY -> {
            val start = calendar.startOfMonth(containing)
            start to calendar.addMonths(start, 1)
        }
    }

    companion object {
        fun fromRaw(raw: String?): BudgetPeriod? = entries.firstOrNull { it.raw == raw }
    }
}

@Serializable
data class Budget(
    val id: String,
    @SerialName("user_id") val userId: String,
    val category: String,
    val period: BudgetPeriod,
    @SerialName("limit_amount") val limitAmount: Money,
    /** Hex "#RRGGBB" elegido a mano, o null para el color por defecto (BudgetColorPalette). */
    val color: String? = null,
    @SerialName("created_at") val createdAt: Timestamp,
    @SerialName("updated_at") val updatedAt: Timestamp,
)

@Serializable
data class NewBudget(
    @SerialName("user_id") val userId: String,
    val category: String,
    val period: BudgetPeriod,
    @SerialName("limit_amount") val limitAmount: Money,
)

/**
 * Lo que se puede cambiar desde la hoja de detalle (BudgetDetailSheet).
 * Como en iOS, `color = null` no viaja (no borra el color guardado).
 */
@Serializable
data class BudgetUpdate(
    @SerialName("limit_amount") val limitAmount: Money,
    val color: String? = null,
)

/** Progreso calculado contra los movimientos del periodo actual (no se guarda). */
data class BudgetProgress(val budget: Budget, val spent: BigDecimal) {
    val id: String get() = budget.id

    val ratio: Double
        get() {
            if (budget.limitAmount.signum() <= 0) return 0.0
            return spent.divide(budget.limitAmount, MathContext.DECIMAL128).toDouble()
        }

    /** Semaforo: verde bien, amarillo atencion, rojo cuidado. */
    enum class Status { ON_TRACK, WARNING, OVER }

    val status: Status
        get() = when {
            ratio >= 1 -> Status.OVER
            ratio >= 0.8 -> Status.WARNING
            else -> Status.ON_TRACK
        }
}
