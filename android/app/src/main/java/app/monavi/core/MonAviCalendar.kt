package app.monavi.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * `Calendar` gregoriano de iOS: zona horaria + primer dia de la semana
 * (1 = domingo ... 7 = sabado, como `Calendar.firstWeekday`). La logica
 * pura lo recibe inyectado; `current` imita a `Calendar.current` (zona y
 * region del telefono).
 */
data class MonAviCalendar(
    val zone: ZoneId = ZoneId.systemDefault(),
    val firstWeekday: Int = weekdayOf(WeekFields.of(Locale.getDefault()).firstDayOfWeek),
) {
    val firstDayOfWeek: DayOfWeek get() = dayOfWeek(firstWeekday)

    fun localDate(instant: Instant): LocalDate = instant.atZone(zone).toLocalDate()
    fun localDateTime(instant: Instant): LocalDateTime = instant.atZone(zone).toLocalDateTime()
    fun zoned(instant: Instant): ZonedDateTime = instant.atZone(zone)

    /** `startOfDay(for:)`. */
    fun startOfDay(instant: Instant): Instant = localDate(instant).atStartOfDay(zone).toInstant()
    fun startOfDay(date: LocalDate): Instant = date.atStartOfDay(zone).toInstant()

    /** `date(from: DateComponents(year:month:day:hour:minute:))`. */
    fun date(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0, second: Int = 0): Instant =
        LocalDateTime.of(year, month, 1, 0, 0).plusDays((day - 1).toLong()).plusHours(hour.toLong())
            .plusMinutes(minute.toLong()).plusSeconds(second.toLong()).atZone(zone).toInstant()

    /** `component(.weekday, from:)`: 1 = domingo ... 7 = sabado. */
    fun weekday(instant: Instant): Int = weekdayOf(localDate(instant).dayOfWeek)

    fun year(instant: Instant): Int = localDate(instant).year
    fun month(instant: Instant): Int = localDate(instant).monthValue
    fun day(instant: Instant): Int = localDate(instant).dayOfMonth
    fun hour(instant: Instant): Int = zoned(instant).hour
    fun minute(instant: Instant): Int = zoned(instant).minute

    /** Primer dia de la semana que contiene `date` (segun `firstWeekday`). */
    fun startOfWeek(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
    fun startOfWeek(instant: Instant): Instant = startOfDay(startOfWeek(localDate(instant)))

    fun startOfMonth(instant: Instant): Instant = startOfDay(localDate(instant).withDayOfMonth(1))

    /** `isDate(_:inSameDayAs:)`. */
    fun isSameDay(a: Instant, b: Instant): Boolean = localDate(a) == localDate(b)
    fun isSameMonth(a: Instant, b: Instant): Boolean {
        val da = localDate(a); val db = localDate(b)
        return da.year == db.year && da.month == db.month
    }
    fun isSameWeek(a: Instant, b: Instant): Boolean = startOfWeek(localDate(a)) == startOfWeek(localDate(b))

    /** `date(byAdding: .day, value:, to:)` (misma hora local). */
    fun addDays(instant: Instant, days: Int): Instant = zoned(instant).plusDays(days.toLong()).toInstant()
    /** `date(byAdding: .month, ...)`: en meses cortos cae en el ultimo dia (31 -> 30). */
    fun addMonths(instant: Instant, months: Int): Instant = zoned(instant).plusMonths(months.toLong()).toInstant()
    fun addYears(instant: Instant, years: Int): Instant = zoned(instant).plusYears(years.toLong()).toInstant()
    fun addHours(instant: Instant, hours: Int): Instant = instant.plusSeconds(hours * 3600L)

    /** `dateComponents([.day], from: startOfDay(a), to: startOfDay(b)).day`. */
    fun daysBetween(from: Instant, to: Instant): Int =
        ChronoUnit.DAYS.between(localDate(from), localDate(to)).toInt()

    /** `dateComponents([.month], from:to:).month` entre dos instantes (meses completos). */
    fun monthsBetween(from: Instant, to: Instant): Int =
        ChronoUnit.MONTHS.between(zoned(from), zoned(to)).toInt()

    /** `range(of: .day, in: .month, for:).count`. */
    fun daysInMonth(instant: Instant): Int = localDate(instant).lengthOfMonth()

    companion object {
        /** `Calendar.current`. */
        val current: MonAviCalendar get() = MonAviCalendar()

        /** Calendario de Panama (sin horario de verano) que usan los widgets y pruebas de iOS. */
        val PANAMA_ZONE: ZoneId = ZoneId.of("America/Panama")

        /** DayOfWeek -> 1 = domingo ... 7 = sabado. */
        fun weekdayOf(day: DayOfWeek): Int = day.value % 7 + 1

        /** 1 = domingo ... 7 = sabado -> DayOfWeek. */
        fun dayOfWeek(weekday: Int): DayOfWeek = DayOfWeek.of((weekday + 5) % 7 + 1)
    }
}
