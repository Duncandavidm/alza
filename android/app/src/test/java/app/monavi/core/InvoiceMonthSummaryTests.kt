package app.monavi.core

import app.monavi.core.dgi.InvoiceMonthSummaryText
import app.monavi.core.dgi.PurchaseComparison
import app.monavi.data.model.InvoiceMonthSummary
import app.monavi.data.model.Purchase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Port de MonAviTests/InvoiceMonthSummaryTests.swift (InvoiceMonthSummaryTests). */
class InvoiceMonthSummaryTests {
    @Test fun testHeadlineWithCashback() {
        val summary = InvoiceMonthSummary(month = "2026-11", receipts = 12, spent = 420.5, cashbackCents = 840, merchantCount = 5)
        assertEquals("Este mes gané $8.40 de cashback con mis facturas", InvoiceMonthSummaryText.headline(summary, isCurrent = true))
        assertEquals("En noviembre gané $8.40 de cashback con mis facturas", InvoiceMonthSummaryText.headline(summary, isCurrent = false))
    }

    @Test fun testHeadlineWithoutCashback() {
        val summary = InvoiceMonthSummary(month = "2026-10", receipts = 1, spent = 10.0, cashbackCents = 0, merchantCount = 1)
        assertEquals("En octubre escaneé 1 factura con MonAvi", InvoiceMonthSummaryText.headline(summary, isCurrent = false))
    }

    @Test fun testShareTextIncludesCodeAndLink() {
        val summary = InvoiceMonthSummary(month = "2026-11", receipts = 3, spent = 30.0, cashbackCents = 120, merchantCount = 2)
        val text = InvoiceMonthSummaryText.shareText(summary, isCurrent = true, code = "ABC123")
        assertTrue(text.contains("ABC123"))
        assertTrue(text.contains(Config.APP_STORE_URL))
        assertFalse(text.contains("DGI"))
        assertFalse(text.contains("1%"))
    }

    @Test fun testRecentMonths() {
        val calendar = MonAviCalendar(PANAMA, firstWeekday = 1)
        val date = calendar.date(2026, 2, 10)
        assertEquals(listOf("2026-02", "2026-01", "2025-12"), InvoiceMonthSummaryText.recentMonths(from = date, count = 3, calendar = calendar))
        assertEquals("diciembre", InvoiceMonthSummaryText.monthName("2026-12"))
        assertEquals("$1,234.50", InvoiceMonthSummaryText.money(1234.5))
    }
}

/** Port de MonAviTests/InvoiceMonthSummaryTests.swift (PurchaseComparisonTests). */
class PurchaseComparisonTests {
    @Test fun testNormalizesNames() {
        assertEquals("leche entera 1l", PurchaseComparison.normalized("LECHE  Entera 1L*"))
        assertEquals("cafe molido", PurchaseComparison.normalized("Café Molido"))
    }

    @Test fun testGroupsAndFindsCheapest() {
        val now = Instant.now()
        val purchases = listOf(
            Purchase(description = "Leche Entera 1L", merchant = "Super A", quantity = 1.0, unitPrice = 1.45, boughtAt = now),
            Purchase(description = "LECHE ENTERA 1L", merchant = "Super B", quantity = 1.0, unitPrice = 1.25, boughtAt = now.minusSeconds(86_400)),
            Purchase(description = "Leche entera 1l", merchant = "Super A", quantity = 1.0, unitPrice = 1.35, boughtAt = now.minusSeconds(10 * 86_400)),
            Purchase(description = "Pan", merchant = "Panadería", quantity = 1.0, unitPrice = 0.5, boughtAt = now),
            Purchase(description = "Bolsa", merchant = "Super A", quantity = 1.0, unitPrice = 0.0, boughtAt = now),
        )
        val groups = PurchaseComparison.group(purchases)
        assertEquals(2, groups.size)
        val milk = groups[0]
        assertEquals("leche entera 1l", milk.key)
        assertEquals(3, milk.purchases)
        assertEquals("Super B", milk.cheapest?.merchant)
        assertEquals("Super A", milk.offers.last().merchant)
        assertEquals(1.45, milk.offers.last().lastPrice, 0.0)
        assertEquals(1.35, milk.offers.last().lowestPrice, 0.0)
        assertEquals(0.20, milk.savingsPerUnit, 0.0001)
        assertEquals("Más barato en Super B: $1.25", PurchaseComparison.summary(milk))
        assertEquals("$0.50 en Panadería", PurchaseComparison.summary(groups[1]))
    }
}
