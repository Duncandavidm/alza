package app.monavi.data.model

import app.monavi.core.i18n.tr
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

// Port de MonAvi/Core/Models/RecurringTransaction.swift

/**
 * Cada cuanto se repite una recurrente. Quincenal se guarda como dos
 * recurrentes mensuales (p.ej. dias 15 y 30).
 */
@Serializable
enum class RecurrenceFrequency(val raw: String) {
    @SerialName("monthly") MONTHLY("monthly"),
    @SerialName("weekly") WEEKLY("weekly"),
    @SerialName("daily") DAILY("daily"),
}

/** Granularidad con la que "ya se registro" (Calendar.Component de iOS). */
enum class LoggingGranularity { MONTH, WEEK_OF_YEAR, DAY }

/** Movimiento fijo que se repite (renta, streaming, gimnasio, salario...). */
@Serializable
data class RecurringTransaction(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("account_id") val accountId: String,
    val name: String,
    val amount: Money,
    @SerialName("movement_type") val movementType: MovementType,
    val category: String? = null,
    @SerialName("day_of_month") val dayOfMonth: Int,
    /** `MONTHLY` si la fila es vieja, viene en null o trae un valor desconocido. */
    val frequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY,
    /** Solo para `WEEKLY`: 1 = domingo ... 7 = sabado (Calendar de iOS). */
    val weekday: Int? = null,
    val active: Boolean,
    /** Columna `date`: llega como "yyyy-MM-dd" (medianoche UTC). */
    @SerialName("last_logged_on") val lastLoggedOn: Timestamp? = null,
    @SerialName("created_at") val createdAt: Timestamp,
    @SerialName("updated_at") val updatedAt: Timestamp,
) {
    val loggingGranularity: LoggingGranularity
        get() = when (frequency) {
            RecurrenceFrequency.MONTHLY -> LoggingGranularity.MONTH
            RecurrenceFrequency.WEEKLY -> LoggingGranularity.WEEK_OF_YEAR
            RecurrenceFrequency.DAILY -> LoggingGranularity.DAY
        }

    /** true si hoy le toca y todavia no se registro en este periodo. */
    fun isDueToday(
        today: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): Boolean {
        if (!active) return false
        val day = today.atZone(zone).toLocalDate()
        when (frequency) {
            RecurrenceFrequency.MONTHLY -> {
                // "30" o "31" en un mes mas corto toca el ultimo dia del mes.
                if (day.dayOfMonth != minOf(dayOfMonth, day.lengthOfMonth())) return false
            }
            RecurrenceFrequency.WEEKLY -> {
                val weekday = weekday ?: return false
                if (iosWeekday(day.dayOfWeek) != weekday) return false
            }
            RecurrenceFrequency.DAILY -> Unit
        }
        val last = lastLoggedOn ?: return true
        return !isSamePeriod(last, today, loggingGranularity, zone, locale)
    }

    /** Igual, con un calendario explicito (zona + primer dia de la semana), como `isDueToday(calendar:today:)`. */
    fun isDueToday(calendar: app.monavi.core.MonAviCalendar, today: Instant = Instant.now()): Boolean {
        if (!active) return false
        val day = calendar.localDate(today)
        when (frequency) {
            RecurrenceFrequency.MONTHLY -> if (day.dayOfMonth != minOf(dayOfMonth, day.lengthOfMonth())) return false
            RecurrenceFrequency.WEEKLY -> {
                val weekday = weekday ?: return false
                if (iosWeekday(day.dayOfWeek) != weekday) return false
            }
            RecurrenceFrequency.DAILY -> Unit
        }
        val last = lastLoggedOn ?: return true
        return when (loggingGranularity) {
            LoggingGranularity.MONTH -> !calendar.isSameMonth(last, today)
            LoggingGranularity.DAY -> !calendar.isSameDay(last, today)
            LoggingGranularity.WEEK_OF_YEAR -> !calendar.isSameWeek(last, today)
        }
    }

    /** Texto corto para listas: "día 15", "cada lunes", "cada día". */
    val scheduleDescription: String
        get() = when (frequency) {
            RecurrenceFrequency.MONTHLY -> tr("día %@", dayOfMonth.toString())
            RecurrenceFrequency.WEEKLY -> tr("cada %@", weekdayName(weekday ?: 2))
            RecurrenceFrequency.DAILY -> tr("cada día")
        }

    companion object {
        /** 1 = domingo ... 7 = sabado. */
        fun weekdayName(weekday: Int): String {
            val names = listOf(tr("domingo"), tr("lunes"), tr("martes"), tr("miércoles"), tr("jueves"), tr("viernes"), tr("sábado"))
            return names[weekday.coerceIn(1, 7) - 1]
        }

        /** DayOfWeek de Java -> 1 = domingo ... 7 = sabado (como Calendar de iOS). */
        fun iosWeekday(day: DayOfWeek): Int = day.value % 7 + 1

        /** `Calendar.isDate(_:equalTo:toGranularity:)` con el calendario del telefono. */
        fun isSamePeriod(
            a: Instant,
            b: Instant,
            granularity: LoggingGranularity,
            zone: ZoneId = ZoneId.systemDefault(),
            locale: Locale = Locale.getDefault(),
        ): Boolean {
            val da = a.atZone(zone).toLocalDate()
            val db = b.atZone(zone).toLocalDate()
            return when (granularity) {
                LoggingGranularity.MONTH -> da.year == db.year && da.month == db.month
                LoggingGranularity.DAY -> da == db
                LoggingGranularity.WEEK_OF_YEAR -> weekStart(da, locale) == weekStart(db, locale)
            }
        }

        private fun weekStart(day: LocalDate, locale: Locale): LocalDate =
            day.with(TemporalAdjusters.previousOrSame(WeekFields.of(locale).firstDayOfWeek))
    }
}

/**
 * Alta de una recurrente. Como en iOS: `category` solo viaja si tiene
 * valor y `weekday` solo si es semanal (el CHECK exige null en el resto;
 * si falta, lunes = 2).
 */
@Serializable(with = NewRecurringTransactionSerializer::class)
data class NewRecurringTransaction(
    val userId: String,
    val accountId: String,
    val name: String,
    val amount: java.math.BigDecimal,
    val movementType: MovementType,
    val category: String?,
    val dayOfMonth: Int,
    val frequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY,
    val weekday: Int? = null,
)

object NewRecurringTransactionSerializer : KSerializer<NewRecurringTransaction> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("NewRecurringTransaction")

    override fun serialize(encoder: Encoder, value: NewRecurringTransaction) {
        val json = encoder as JsonEncoder
        json.encodeJsonElement(buildJsonObject {
            put("user_id", value.userId)
            put("account_id", value.accountId)
            put("name", value.name)
            put("amount", json.json.encodeToJsonElement(BigDecimalSerializer, value.amount))
            put("movement_type", value.movementType.raw)
            value.category?.let { put("category", it) }
            put("day_of_month", value.dayOfMonth)
            put("frequency", value.frequency.raw)
            if (value.frequency == RecurrenceFrequency.WEEKLY) put("weekday", value.weekday ?: 2)
        })
    }

    override fun deserialize(decoder: Decoder): NewRecurringTransaction =
        throw UnsupportedOperationException("NewRecurringTransaction solo se escribe")
}
