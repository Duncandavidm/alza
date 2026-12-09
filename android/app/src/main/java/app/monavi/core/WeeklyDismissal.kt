package app.monavi.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Port de `WeeklyDismissal.swift`: algo de Hoy que se cierra con la X «por
 * esta semana» (p. ej. «Tu salud financiera») queda oculto hasta el lunes
 * siguiente. Se guarda el momento en que se cerró (segundos desde 1970).
 */
object WeeklyDismissal {
    /** Lunes 00:00 de la semana de `instant`, en la zona del teléfono. */
    fun weekStart(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): Instant =
        instant.atZone(zone).toLocalDate()
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .atStartOfDay(zone).toInstant()

    /** true mientras siga la misma semana en que se cerró. 0 = nunca se cerró. */
    fun isHidden(dismissedAt: Double, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (dismissedAt <= 0) return false
        val dismissed = Instant.ofEpochMilli((dismissedAt * 1000).toLong())
        if (dismissed.isAfter(now)) return false
        return weekStart(dismissed, zone) == weekStart(now, zone)
    }
}
