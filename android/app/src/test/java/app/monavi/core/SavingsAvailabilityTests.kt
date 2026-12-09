package app.monavi.core

import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.SavingsAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/** 1.0.4: ahorro bloqueado hasta una fecha ("disponible en diciembre"). */
class SavingsAvailabilityTests {
    private val calendar = panamaCalendar

    private fun date(year: Int, month: Int, day: Int, hour: Int = 12): Instant = calendar.date(year, month, day, hour)

    private fun account(balance: BigDecimal, availableOn: String?): Account = Account(
        id = UUID.randomUUID().toString(), userId = UUID.randomUUID().toString(), name = "Ahorros", type = AccountType.SAVINGS,
        balance = balance, currency = "USD", createdAt = Instant.now(), updatedAt = Instant.now(), debtId = null, availableOn = availableOn,
    )

    @Test
    fun testNoLockIsAlwaysAvailableAndNeverAsks() {
        val free = account(d(3000), null)
        assertFalse(SavingsAvailability.isLocked(free, now = date(2026, 11, 21), zone = PANAMA))
        assertFalse(SavingsAvailability.isDue(free, now = date(2026, 12, 1), zone = PANAMA))
    }

    @Test
    fun testLockedUntilDecemberThenDue() {
        val locked = account(d(3000), "2026-12-01")
        assertTrue(SavingsAvailability.isLocked(locked, now = date(2026, 11, 21), zone = PANAMA))
        assertFalse(SavingsAvailability.isDue(locked, now = date(2026, 11, 30), zone = PANAMA))
        // El mismo dia (a cualquier hora) y despues: se pregunta.
        assertTrue(SavingsAvailability.isDue(locked, now = date(2026, 12, 1, hour = 7), zone = PANAMA))
        assertFalse(SavingsAvailability.isLocked(locked, now = date(2026, 12, 1, hour = 7), zone = PANAMA))
        assertTrue(SavingsAvailability.isDue(locked, now = date(2026, 12, 15), zone = PANAMA))
    }

    @Test
    fun testEmptyAccountDoesNotAsk() {
        val empty = account(d(0), "2026-12-01")
        assertFalse(SavingsAvailability.isDue(empty, now = date(2026, 12, 2), zone = PANAMA))
    }

    @Test
    fun testDateRoundTripAndSuggestion() {
        val parsed = SavingsAvailability.date("2026-12-01")!!
        assertEquals("2026-12-01", SavingsAvailability.string(parsed))
        val suggestion = SavingsAvailability.suggestedDate(now = date(2026, 11, 21), zone = PANAMA)
        assertEquals("2026-12-01", SavingsAvailability.string(suggestion))
        val nextYear = SavingsAvailability.suggestedDate(now = date(2026, 12, 20), zone = PANAMA)
        assertEquals("2027-12-01", SavingsAvailability.string(nextYear))
    }
}
