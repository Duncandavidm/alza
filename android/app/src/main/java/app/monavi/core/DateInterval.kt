package app.monavi.core

import java.time.Instant

/** `DateInterval` de Foundation. */
data class DateInterval(val start: Instant, val end: Instant) {
    /** Segundos entre inicio y fin (`duration`). */
    val duration: Double get() = (end.toEpochMilli() - start.toEpochMilli()) / 1000.0

    /** Como Foundation: incluye ambos extremos. */
    fun contains(date: Instant): Boolean = date >= start && date <= end
}
