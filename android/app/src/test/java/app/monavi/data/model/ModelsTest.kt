package app.monavi.data.model

import app.monavi.core.Cashback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Decodificacion como iOS y logica pura de los modelos (pruebas portadas de MonAviTests). */
class ModelsTest {
    private val panama: ZoneId = ZoneId.of("America/Panama")

    @Test
    fun decodesTransactionWithNumericAndStringMoneyAndIsoDates() {
        val json = """
            {"id":"a","user_id":"u","account_id":"c","amount":-12.50,"movement_type":"gasto",
             "category":"Comida","description":null,"tags":["super"],
             "occurred_at":"2026-11-15T17:00:00+00:00","created_at":"2026-11-15T17:00:01.123456+00:00",
             "extra_column":"ignored"}
        """.trimIndent()
        val tx = MonAviJson.decodeFromString<FinanceTransaction>(json)
        assertEquals(0, tx.amount.compareTo(BigDecimal("-12.50")))
        assertEquals(MovementType.GASTO, tx.movementType)
        assertEquals(Instant.parse("2026-11-15T17:00:00Z"), tx.occurredAt)
        assertFalse(tx.isFromInvoice)

        val asString = MonAviJson.decodeFromString<FinanceTransaction>(json.replace("-12.50", "\"-12.50\""))
        assertEquals(0, asString.amount.compareTo(BigDecimal("-12.50")))
    }

    @Test
    fun encodesNewTransactionLikeIos() {
        val new = NewTransaction(
            userId = "u", accountId = "c", amount = BigDecimal("-3.10"),
            movementType = MovementType.GASTO, category = null, description = "Cafe",
            occurredAt = Instant.parse("2026-11-15T17:00:00Z"),
        )
        val text = MonAviJson.encodeToString(NewTransaction.serializer(), new)
        assertTrue(text, text.contains("\"amount\":-3.10"))
        assertTrue(text, text.contains("\"movement_type\":\"gasto\""))
        assertTrue(text, text.contains("\"occurred_at\":\"2026-11-15T17:00:00.000Z\""))
        // nil no viaja (encodeIfPresent de iOS).
        assertFalse(text, text.contains("\"category\""))
    }

    @Test
    fun pointsBalanceMissingColumnsAreZero() {
        val balance = MonAviJson.decodeFromString<PointsBalance>("""{"user_id":"u","confirmed_points":120,"habit_points":null}""")
        assertEquals(120, balance.confirmedPoints)
        assertEquals(0, balance.pendingPoints)
        assertEquals(0, balance.habitPoints)
        assertEquals(120, balance.spendable(RewardCurrency.CASHBACK))
    }

    @Test
    fun userCategoryDefaultsLikeIos() {
        val category = MonAviJson.decodeFromString<UserCategory>("""{"id":"x","name":"Gym","kind":"rara"}""")
        assertEquals("🏷️", category.emoji)
        assertEquals(UserCategoryKind.GASTO, category.kind)
        assertNull(category.userId)
    }

    @Test
    fun accountBalanceAdjustment() {
        assertEquals(BigDecimal("-412.35"), AccountBalanceAdjustment.storedBalance(BigDecimal("412.35"), AccountType.CREDIT_CARD))
        assertEquals(BigDecimal("-50"), AccountBalanceAdjustment.storedBalance(BigDecimal("-50"), AccountType.CREDIT_CARD))
        assertEquals(BigDecimal("1245.30"), AccountBalanceAdjustment.storedBalance(BigDecimal("1245.30"), AccountType.CHECKING))
    }

    @Test
    fun cashbackFormatsCentsAsDollars() {
        assertEquals("$0.00", Cashback.format(0))
        assertEquals("$0.05", Cashback.format(5))
        assertEquals("$3.50", Cashback.format(350))
        assertEquals("$1,000.00", Cashback.format(100000))
    }

    @Test
    fun budgetMonthlyRangeIsCalendarMonth() {
        val mid = LocalDateTime.of(2026, 11, 15, 12, 0).atZone(panama).toInstant()
        val (start, end) = BudgetPeriod.MONTHLY.currentRange(mid, panama, Locale.US)
        assertEquals(LocalDateTime.of(2026, 11, 1, 0, 0).atZone(panama).toInstant(), start)
        assertEquals(LocalDateTime.of(2026, 12, 1, 0, 0).atZone(panama).toInstant(), end)
    }

    @Test
    fun budgetWeeklyRangeSpansSevenDaysFromFirstWeekday() {
        val mid = LocalDateTime.of(2026, 11, 15, 12, 0).atZone(panama).toInstant()
        val (start, end) = BudgetPeriod.WEEKLY.currentRange(mid, panama, Locale.forLanguageTag("es-PA"))
        assertEquals(7L, ChronoUnit.DAYS.between(start, end))
        assertTrue(!start.isAfter(mid) && mid.isBefore(end))
    }

    private fun progress(spent: String, limit: String) = BudgetProgress(
        Budget(
            id = "b", userId = "u", category = "Comida", period = BudgetPeriod.MONTHLY,
            limitAmount = BigDecimal(limit), color = null, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
        ),
        BigDecimal(spent),
    )

    @Test
    fun budgetRatioAndStatusThresholds() {
        assertEquals(0.25, progress("50", "200").ratio, 0.0001)
        assertEquals(0.0, progress("10", "0").ratio, 0.0)
        assertEquals(BudgetProgress.Status.ON_TRACK, progress("50", "200").status)
        assertEquals(BudgetProgress.Status.WARNING, progress("160", "200").status)
        assertEquals(BudgetProgress.Status.WARNING, progress("199", "200").status)
        assertEquals(BudgetProgress.Status.OVER, progress("200", "200").status)
        assertEquals(BudgetProgress.Status.OVER, progress("250", "200").status)
    }

    @Test
    fun aiQuotaCaption() {
        assertEquals("Te quedan 97 preguntas este mes", AIQuotaEntry(3, 100, 97, "month").askCaption)
        assertEquals("Te queda 1 pregunta este mes", AIQuotaEntry(99, 100, 1, "month").askCaption)
        assertEquals("Ya no te quedan preguntas este mes", AIQuotaEntry(100, 100, 0, "month").askCaption)
    }

    @Test
    fun dateOnlyColumnsParseAsUtcMidnight() {
        assertEquals(Instant.parse("2026-12-24T00:00:00Z"), InvoiceDateFormat.date("2026-12-24"))
        assertEquals("2026-12-24", InvoiceDateFormat.string(Instant.parse("2026-12-24T00:00:00Z")))
        assertNull(InvoiceDateFormat.date(null))
    }
}
