package app.monavi.core

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Port de `WeeklyDismissalTests.swift`. */
class WeeklyDismissalTests {
    private val zone = ZoneId.of("America/Panama")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant()
    private fun secs(y: Int, m: Int, d: Int, h: Int = 12) = at(y, m, d, h).epochSecond.toDouble()

    @Test fun neverDismissedIsVisible() {
        assertFalse(WeeklyDismissal.isHidden(0.0, at(2026, 12, 9), zone))
    }

    @Test fun hiddenForTheRestOfTheWeek() {
        val dismissed = secs(2026, 12, 9)
        assertTrue(WeeklyDismissal.isHidden(dismissed, at(2026, 12, 9, 18), zone))
        assertTrue(WeeklyDismissal.isHidden(dismissed, at(2026, 12, 13, 23), zone))
    }

    @Test fun showsAgainOnMonday() {
        assertFalse(WeeklyDismissal.isHidden(secs(2026, 12, 13, 22), at(2026, 12, 14, 0), zone))
    }

    @Test fun weekStartsOnMonday() {
        val start = WeeklyDismissal.weekStart(at(2026, 12, 13), zone).atZone(zone)
        assertEquals(DayOfWeek.MONDAY, start.dayOfWeek)
        assertEquals(7, start.dayOfMonth)
    }

    @Test fun dismissalInTheFutureDoesNotHide() {
        assertFalse(WeeklyDismissal.isHidden(secs(2027, 1, 20), at(2026, 12, 9), zone))
    }
}
