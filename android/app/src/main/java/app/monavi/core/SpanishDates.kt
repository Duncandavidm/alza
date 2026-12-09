package app.monavi.core

import java.time.Instant
import java.time.ZoneId

/**
 * Nombres de meses y días como los escribe iOS con `Locale.monavi`
 * (español: "agosto de 2028", "12 de octubre", "lunes"). Escritos a mano
 * para no depender de los datos de locale de la JVM / Android.
 */
object SpanishDates {
    private val MONTHS = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )
    private val MONTHS_SHORT = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic")

    /** 1 = domingo ... 7 = sábado (como `Calendar.component(.weekday)`). */
    private val WEEKDAYS = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")

    /** 1...12 -> "enero". */
    fun monthName(month: Int): String = MONTHS[month - 1]

    /** 1...12 -> "ene" (`.month(.abbreviated)`). */
    fun shortMonthName(month: Int): String = MONTHS_SHORT[month - 1]

    /** 1 = domingo ... 7 = sábado -> "domingo". */
    fun weekdayName(weekday: Int): String = WEEKDAYS[weekday - 1]

    /** `.dateTime.month(.wide).year()` -> "agosto de 2028". */
    fun monthYear(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
        val date = instant.atZone(zone).toLocalDate()
        return "${monthName(date.monthValue)} de ${date.year}"
    }

    /** `.dateTime.day().month(.wide)` -> "12 de octubre". */
    fun dayMonth(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
        val date = instant.atZone(zone).toLocalDate()
        return "${date.dayOfMonth} de ${monthName(date.monthValue)}"
    }
}
