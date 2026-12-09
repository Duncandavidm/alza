package app.monavi.core.recurring

import app.monavi.core.L
import app.monavi.core.MonAviCalendar
import app.monavi.core.SpanishDates
import app.monavi.core.alphanumericWords
import app.monavi.core.dividedBy
import app.monavi.core.foldedLowercase
import app.monavi.core.swiftCount
import app.monavi.core.trimSwift
import java.math.BigDecimal
import java.time.Instant

// Port de MonAvi/Core/RecurringDetector.swift

/**
 * "Este gasto se repite cada mes": si la persona anoto el mismo gasto (misma
 * descripcion, monto parecido) una vez en dos meses seguidos y todavia no es
 * un pago fijo, MonAvi le propone guardarlo como fijo.
 */
object RecurringDetector {
    data class Entry(
        val description: String,
        /** Magnitud (positiva). */
        val amount: BigDecimal,
        val date: Instant,
        val accountId: String,
        val category: String?,
    )

    data class Suggestion(
        /** Descripcion normalizada: sirve para "No, gracias". */
        val id: String,
        val name: String,
        /** El ultimo monto pagado. */
        val amount: BigDecimal,
        val dayOfMonth: Int,
        val accountId: String,
        val category: String?,
        /** Los dos meses en que aparecio, ej. "octubre y noviembre". */
        val monthsText: String,
        /** "el 12 de octubre y el 13 de noviembre". */
        val datesText: String,
        /** Fecha del ultimo pago anotado. */
        val lastDate: Instant,
        /** true si el ultimo pago ya es de este mes. */
        val paidThisMonth: Boolean,
    ) {
        /**
         * Cuando preguntar "¿Este mes ya lo pagaste?": el mismo dia, el mes
         * siguiente al ultimo pago (29-31 = ultimo dia en meses cortos), a las 9.
         */
        fun nextDueDate(calendar: MonAviCalendar = MonAviCalendar.current): Instant? {
            val nextMonth = calendar.addMonths(lastDate, 1)
            val local = calendar.localDate(nextMonth)
            val day = minOf(dayOfMonth, local.lengthOfMonth())
            return calendar.date(local.year, local.monthValue, day, 9)
        }
    }

    fun normalize(text: String): String = text.foldedLowercase().alphanumericWords().joinToString(" ")

    /**
     * @param entries gastos de los ultimos ~3 meses.
     * @param existingNames nombres de los pagos fijos que ya tiene.
     * @param dismissed claves que ya rechazo.
     */
    fun suggestions(
        entries: List<Entry>,
        existingNames: List<String>,
        dismissed: Set<String>,
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
    ): List<Suggestion> {
        val existing = existingNames.map(::normalize).filter { it.isNotEmpty() }
        val currentMonth = monthIndex(now, calendar)

        // iOS agrupa en un Dictionary (orden sin garantia); aqui, por orden de aparicion.
        val groups = entries.filter { normalize(it.description).swiftCount() >= 3 }.groupBy { normalize(it.description) }
        val result = mutableListOf<Suggestion>()

        for ((key, items) in groups) {
            if (key in dismissed) continue
            if (existing.any { it == key || it.contains(key) || key.contains(it) }) continue

            val byMonth = items.groupBy { monthIndex(it.date, calendar) }
            // Algo que se compra varias veces al mes (super, gasolina) no es un pago fijo.
            if (!byMonth.values.all { it.size == 1 }) continue

            // Dos meses seguidos dentro de los ultimos 3 (este incluido).
            val months = byMonth.keys.filter { it >= currentMonth - 2 && it <= currentMonth }.sorted()
            val pair = months.zipWithNext().lastOrNull { it.second - it.first == 1 } ?: continue
            val first = byMonth[pair.first]?.firstOrNull() ?: continue
            val second = byMonth[pair.second]?.firstOrNull() ?: continue

            // Montos parecidos (un 30% como maximo).
            val low = first.amount.min(second.amount)
            val high = first.amount.max(second.amount)
            if (high.signum() <= 0 || low.dividedBy(high) < BigDecimal("0.7")) continue

            val firstDay = calendar.day(first.date)
            val secondDay = calendar.day(second.date)
            result.add(
                Suggestion(
                    id = key,
                    name = displayName(second.description),
                    amount = second.amount,
                    dayOfMonth = secondDay,
                    accountId = second.accountId,
                    category = second.category ?: first.category,
                    monthsText = L("%@ y %@", monthName(first.date, calendar), monthName(second.date, calendar)),
                    datesText = L("el %@ de %@ y el %@ de %@", "$firstDay", monthName(first.date, calendar), "$secondDay", monthName(second.date, calendar)),
                    lastDate = second.date,
                    paidThisMonth = pair.second == currentMonth,
                )
            )
        }
        return result.sortedByDescending { it.amount }
    }

    /** "luz" -> "Luz" (si la escribio todo en minuscula). */
    fun displayName(text: String): String {
        val trimmed = text.trimSwift()
        if (trimmed != trimmed.lowercase() || trimmed.isEmpty()) return trimmed
        val first = trimmed.codePointAt(0)
        val head = String(Character.toChars(first)).uppercase()
        return head + trimmed.substring(Character.charCount(first))
    }

    private fun monthIndex(date: Instant, calendar: MonAviCalendar): Int =
        calendar.year(date) * 12 + calendar.month(date) - 1

    private fun monthName(date: Instant, calendar: MonAviCalendar): String =
        SpanishDates.monthName(calendar.month(date))
}
