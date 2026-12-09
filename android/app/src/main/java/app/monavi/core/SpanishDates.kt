package app.monavi.core

import app.monavi.core.i18n.AppLanguage
import java.time.Instant
import java.time.ZoneId

/**
 * Nombres de meses y días como los escribe iOS con `Locale.monavi`
 * (español: "agosto de 2028", "12 de octubre", "lunes"). Escritos a mano
 * para no depender de los datos de locale de la JVM / Android.
 *
 * Con la app en inglés ([AppLanguage.ENGLISH]) da los nombres y formatos de
 * en_US ("August 2028", "October 12", "Monday"), como iOS con `Locale.monavi`.
 */
object SpanishDates {
    private val MONTHS = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )
    private val MONTHS_SHORT = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic")

    /** 1 = domingo ... 7 = sábado (como `Calendar.component(.weekday)`). */
    private val WEEKDAYS = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")

    private val EN_MONTHS = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )
    private val EN_MONTHS_SHORT = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val EN_WEEKDAYS = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    private val EN_WEEKDAYS_SHORT = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    private val english: Boolean get() = AppLanguage.current == AppLanguage.ENGLISH

    /** 1...12 -> "enero" ("January" en inglés). */
    fun monthName(month: Int): String = (if (english) EN_MONTHS else MONTHS)[month - 1]

    /** 1...12 -> "ene" (`.month(.abbreviated)`; "Jan" en inglés). */
    fun shortMonthName(month: Int): String = (if (english) EN_MONTHS_SHORT else MONTHS_SHORT)[month - 1]

    /** 1 = domingo ... 7 = sábado -> "domingo" ("Sunday" en inglés). */
    fun weekdayName(weekday: Int): String = (if (english) EN_WEEKDAYS else WEEKDAYS)[weekday - 1]

    /** `.dateTime.month(.wide).year()` -> "agosto de 2028". */
    fun monthYear(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
        val date = instant.atZone(zone).toLocalDate()
        if (english) return "${monthName(date.monthValue)} ${date.year}"
        return "${monthName(date.monthValue)} de ${date.year}"
    }

    /** `.dateTime.day().month(.wide)` -> "12 de octubre". */
    fun dayMonth(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
        val date = instant.atZone(zone).toLocalDate()
        if (english) return "${monthName(date.monthValue)} ${date.dayOfMonth}"
        return "${date.dayOfMonth} de ${monthName(date.monthValue)}"
    }

    private val WEEKDAYS_SHORT = listOf("dom", "lun", "mar", "mié", "jue", "vie", "sáb")

    /** 1 = domingo ... 7 = sábado -> "lun" (`EEE` en español). */
    fun shortWeekdayName(weekday: Int): String = (if (english) EN_WEEKDAYS_SHORT else WEEKDAYS_SHORT)[weekday - 1]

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
