package app.monavi.core

import app.monavi.core.dgi.DgiCategorySplitLine
import app.monavi.core.dgi.DgiInvoiceLookupLogic
import app.monavi.core.dgi.DgiLookupOutcome
import app.monavi.core.dgi.DgiLookupResponse
import app.monavi.data.model.DgiCashbackStatus
import app.monavi.data.model.MonAviJson
import app.monavi.data.model.TransactionCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import kotlinx.serialization.decodeFromString
import org.junit.Test
import java.time.Instant

/**
 * Port de MonAviTests/DgiInvoiceLookupTests.swift: logica pura de "leer tu
 * factura" (lookup-dgi-receipt).
 */
class DgiInvoiceLookupTests {

    // MARK: - Categoria

    @Test fun testCategoryMapsKnownRawValues() {
        assertEquals(TransactionCategory.GROCERIES, DgiInvoiceLookupLogic.category("Supermercado"))
        assertEquals(TransactionCategory.HEALTH, DgiInvoiceLookupLogic.category("Salud"))
        assertEquals(TransactionCategory.FOOD, DgiInvoiceLookupLogic.category(" Comida "))
    }

    @Test fun testCategoryUnknownEmptyOrIncomeIsNil() {
        assertNull(DgiInvoiceLookupLogic.category(null))
        assertNull(DgiInvoiceLookupLogic.category(""))
        assertNull(DgiInvoiceLookupLogic.category("Ferretería"))
        assertNull(DgiInvoiceLookupLogic.category("supermercado"))
        assertNull(DgiInvoiceLookupLogic.category("Ingreso"))
    }

    // MARK: - Montos

    @Test fun testDecimalFromDollarsRoundsToCents() {
        assertDec("12.34", DgiInvoiceLookupLogic.decimal(12.34))
        assertDec("0.3", DgiInvoiceLookupLogic.decimal(0.1 + 0.2))
        assertDec(7, DgiInvoiceLookupLogic.decimal(7.0))
    }

    @Test fun testAmountText() {
        assertEquals("12.50", DgiInvoiceLookupLogic.amountText(d("12.5")))
        assertEquals("0.07", DgiInvoiceLookupLogic.amountText(d("0.07")))
        assertEquals("1234.00", DgiInvoiceLookupLogic.amountText(d(1234)))
    }

    // MARK: - Reparto en centavos

    @Test fun testAllocateKeepsExactTotal() {
        val shares = DgiInvoiceLookupLogic.allocate(1000, listOf(1, 1, 1))
        assertEquals(1000, shares.sum())
        assertEquals(listOf(334, 333, 333), shares)
    }

    @Test fun testAllocateIsProportional() {
        assertEquals(listOf(1500, 500), DgiInvoiceLookupLogic.allocate(2000, listOf(1500, 500)))
    }

    @Test fun testAllocateScalesToEditedTotal() {
        // Desglose de $15.00 + $5.00 pero el usuario dejo $21.01.
        val shares = DgiInvoiceLookupLogic.allocate(2101, listOf(1500, 500))
        assertEquals(2101, shares.sum())
        assertEquals(listOf(1576, 525), shares)
    }

    @Test fun testAllocateWithZeroWeightsSplitsEvenly() {
        assertEquals(listOf(3, 2), DgiInvoiceLookupLogic.allocate(5, listOf(0, 0)))
        assertEquals(emptyList<Int>(), DgiInvoiceLookupLogic.allocate(100, emptyList()))
    }

    @Test fun testSplitLinesSumExactlyToTotalAndMergeDuplicates() {
        val breakdown = listOf(
            DgiCategorySplitLine("Supermercado", TransactionCategory.GROCERIES, d("10.00")),
            DgiCategorySplitLine("Salud", TransactionCategory.HEALTH, d("3.33")),
            DgiCategorySplitLine("Supermercado", TransactionCategory.GROCERIES, d("1.00")),
            DgiCategorySplitLine("Mascotas", TransactionCategory.PETS, d(0)),
        )
        val total = d("14.34")
        val lines = DgiInvoiceLookupLogic.splitLines(breakdown, total)

        assertEquals(listOf("Supermercado", "Salud"), lines.map { it.categoryName })
        // 1434 centavos repartidos 1100:333; el centavo que sobra va al
        // residuo mayor (Supermercado).
        assertEquals(2, lines.size)
        assertDec("11.01", lines[0].amount)
        assertDec("3.33", lines[1].amount)
        assertDec(total, lines.sumOfDecimal { it.amount })
    }

    @Test fun testSplitLinesOddTotal() {
        val breakdown = listOf(
            DgiCategorySplitLine("A", null, d(1)),
            DgiCategorySplitLine("B", null, d(1)),
            DgiCategorySplitLine("C", null, d(1)),
        )
        val total = d("0.10")
        val lines = DgiInvoiceLookupLogic.splitLines(breakdown, total)
        assertDec(total, lines.sumOfDecimal { it.amount })
        assertEquals(3, lines.size)
        assertDec("0.04", lines[0].amount)
        assertDec("0.03", lines[1].amount)
        assertDec("0.03", lines[2].amount)
    }

    @Test fun testIndexOfLargestPrefersFirstOnTie() {
        assertEquals(1, DgiInvoiceLookupLogic.indexOfLargest(listOf(d(1), d(5), d(5), d(2))))
        assertNull(DgiInvoiceLookupLogic.indexOfLargest(emptyList()))
    }

    @Test fun testSplitDescription() {
        assertEquals(
            "Super 99 · Supermercado",
            DgiInvoiceLookupLogic.splitDescription(merchant = "Super 99", categoryName = "Supermercado"),
        )
    }

    // MARK: - Respuesta de la Edge Function

    private fun decode(json: String): DgiLookupResponse = MonAviJson.decodeFromString(DgiLookupResponse.serializer(), json)

    @Test fun testConfirmedResponse() {
        val response = decode(
            """
            {"status":"confirmada","merchant_name":"Super 99","amount":20.5,
             "authorized_at":"2026-11-05T14:32:00-05:00","payment_methods":["Tarjeta Crédito"],
             "items":[{"description":"Leche","quantity":2,"total":3.5,"category":"Supermercado"},
                      {"description":"Ibuprofeno","quantity":null,"total":null,"category":"Salud"}],
             "suggested_category":"Supermercado",
             "breakdown":[{"category":"Supermercado","amount":15.5},{"category":"Salud","amount":5}],
             "income_total":0,"backed_total":0,"income_backs_purchase":false}
            """.trimIndent(),
        )

        val outcome = DgiInvoiceLookupLogic.outcome(response)
        val details = (outcome as? DgiLookupOutcome.Confirmed)?.details ?: return fail("Se esperaba confirmada")
        assertEquals("Super 99", details.merchantName)
        assertDec("20.5", details.amount)
        assertEquals(TransactionCategory.GROCERIES, details.suggestedCategory)
        assertEquals(listOf("Tarjeta Crédito"), details.paymentMethods)
        assertEquals(2, details.items.size)
        assertNull(details.items[1].quantity)
        assertEquals(listOf(TransactionCategory.GROCERIES, TransactionCategory.HEALTH), details.breakdown.map { it.category })
        assertFalse(details.incomeBacksPurchase)
        assertEquals(Instant.ofEpochSecond(1_793_907_120), details.authorizedAt)
        assertTrue(DgiLookupOutcome.Confirmed(details).showsIncomeNotice)
    }

    @Test fun testConfirmedWithUnknownCategoryAndBackedIncome() {
        val response = decode(
            """
            {"status":"confirmada","merchant_name":null,"amount":null,"authorized_at":null,
             "payment_methods":[],"items":[],"suggested_category":"Ferretería","breakdown":[],
             "income_total":500,"backed_total":10,"income_backs_purchase":true}
            """.trimIndent(),
        )
        val details = (DgiInvoiceLookupLogic.outcome(response) as? DgiLookupOutcome.Confirmed)?.details
            ?: return fail("Se esperaba confirmada")
        assertNull(details.suggestedCategory)
        assertNull(details.merchantName)
        assertNull(details.amount)
        assertNull(details.authorizedAt)
        assertFalse(DgiLookupOutcome.Confirmed(details).showsIncomeNotice)
    }

    @Test fun testPendingAndUnavailableAreManual() {
        val pending = DgiInvoiceLookupLogic.outcome(decode("""{"status":"pendiente","income_total":0,"backed_total":0}"""))
        assertEquals(DgiLookupOutcome.Manual(d(0)), pending)
        assertTrue(pending.showsIncomeNotice)

        val unavailable = DgiInvoiceLookupLogic.outcome(decode("""{"status":"no_disponible","income_total":120.25,"backed_total":0}"""))
        assertEquals(DgiLookupOutcome.Manual(d("120.25")), unavailable)
        assertFalse(unavailable.showsIncomeNotice)
    }

    @Test fun testDuplicate() {
        val outcome = DgiInvoiceLookupLogic.outcome(
            decode("""{"status":"duplicada","mine":false,"message":"Esta factura ya fue registrada por otra cuenta."}"""),
        )
        assertEquals(DgiLookupOutcome.Duplicate(message = "Esta factura ya fue registrada por otra cuenta.", mine = false), outcome)
        assertFalse(outcome.showsIncomeNotice)
    }

    @Test fun testUnknownStatusFails() {
        assertEquals(DgiLookupOutcome.Failed, DgiInvoiceLookupLogic.outcome(decode("""{"status":"otro"}""")))
        assertFalse(DgiLookupOutcome.Failed.showsIncomeNotice)
        assertFalse(DgiLookupOutcome.RateLimited.showsIncomeNotice)
    }

    // MARK: - Estado del cashback en la lista

    @Test fun testCashbackStatusDecodingAndTexts() {
        val decoded = MonAviJson.decodeFromString<List<DgiCashbackStatus>>("""["acreditado","sin_ingreso","vencido"]""")
        assertEquals(listOf(DgiCashbackStatus.ACREDITADO, DgiCashbackStatus.SIN_INGRESO, DgiCashbackStatus.VENCIDO), decoded)
        assertEquals("Cashback acreditado", DgiCashbackStatus.ACREDITADO.explanation)
        assertEquals("Cashback pendiente: registra tus ingresos (o verifícalos si pasan del tope) para recibirlo", DgiCashbackStatus.SIN_INGRESO.explanation)
        assertEquals("Cashback vencido (sin ingresos registrados)", DgiCashbackStatus.VENCIDO.explanation)
    }
}
