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

    private val WEEKDAYS_SHORT = listOf("dom", "lun", "mar", "mié", "jue", "vie", "sáb")

    /** 1 = domingo ... 7 = sábado -> "lun" (`EEE` en español). */
    fun shortWeekdayName(weekday: Int): String = WEEKDAYS_SHORT[weekday - 1]

    /**
     * `DateFormatter` con `dateFormat` y locale español, para los patrones
     * que usa la app: `EEEE`, `EEE`, `d`, `dd`, `MMMM`, `MMM`, `MM`, `M`,
     * `yyyy`, `yy` y texto entre comillas simples.
     */
    fun format(instant: Instant, zone: ZoneId, pattern: String): String {
        val date = instant.atZone(zone).toLocalDate()
        val weekday = date.dayOfWeek.value % 7 + 1
        val out = StringBuilder()
        var i = 0
        while (i < pattern.length) {
            val c = pattern[i]
            if (c == '\'') {
                val end = pattern.indexOf('\'', i + 1).let { if (it < 0) pattern.length else it }
                out.append(pattern, i + 1, end)
                i = end + 1
                continue
            }
            if (!c.isLetter()) { out.append(c); i++; continue }
            var j = i
            while (j < pattern.length && pattern[j] == c) j++
            val n = j - i
            out.append(
                when (c) {
                    'E' -> if (n >= 4) weekdayName(weekday) else shortWeekdayName(weekday)
                    'd' -> if (n >= 2) "%02d".format(date.dayOfMonth) else date.dayOfMonth.toString()
                    'M', 'L' -> when {
                        n >= 4 -> monthName(date.monthValue)
                        n == 3 -> shortMonthName(date.monthValue)
                        n == 2 -> "%02d".format(date.monthValue)
                        else -> date.monthValue.toString()
                    }
                    'y' -> if (n == 2) "%02d".format(date.year % 100) else date.year.toString()
                    else -> pattern.substring(i, j)
                }
            )
            i = j
        }
        return out.toString()
    }
}
