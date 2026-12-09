package app.monavi.features.dgi

import app.monavi.core.dgi.DgiLookupOutcome
import app.monavi.data.model.DgiReceiptStatus
import app.monavi.data.model.TransactionCategory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class DgiReceiptsModelTest {
    private fun model(backend: FakeDgiBackend) = DgiReceiptsModel(backend, now = { DgiFixtures.NOW })

    @Test
    fun refreshCargaConsentimientoFacturasYCuentas() = runBlocking {
        val backend = FakeDgiBackend(consent = false, receipts = mutableListOf(DgiFixtures.receipt("r1", DgiReceiptStatus.CONFIRMADA)))
        val model = model(backend)
        model.refresh("u1")
        assertEquals(false, model.hasConsented)
        assertEquals(1, model.receipts.size)
        assertEquals(2, model.accounts.size)
        assertTrue(model.hasLoaded)
        assertFalse(model.isLoading)
        model.giveConsent("u1")
        assertEquals(true, model.hasConsented)
    }

    @Test
    fun qrInvalidoDaMensaje() = runBlocking {
        val result = model(FakeDgiBackend()).scanAndLookup("https://example.com/nada", "u1")
        assertTrue(result is ScanProcessResult.Invalid)
    }

    @Test
    fun facturaYaEscaneadaNoConsultaLaDgi() = runBlocking {
        val backend = FakeDgiBackend(scannedByMe = true)
        val result = model(backend).scanAndLookup(DgiFixtures.QR, "u1")
        assertEquals(ScanProcessResult.Invalid("Ya escaneaste esta factura antes."), result)
        assertEquals(0, backend.lookups)
    }

    @Test
    fun facturaDelMesAnteriorFueraDeGraciaEsVieja() = runBlocking {
        val model = DgiReceiptsModel(FakeDgiBackend(), now = { java.time.Instant.parse("2026-12-20T15:00:00Z") })
        val result = model.scanAndLookup(DgiFixtures.QR, "u1")
        assertTrue((result as ScanProcessResult.Invalid).message.startsWith("Esta factura es de un mes anterior"))
    }

    @Test
    fun lecturaConfirmadaLlenaMontoComercioYCategoria() = runBlocking {
        val result = model(FakeDgiBackend()).scanAndLookup(DgiFixtures.QR, "u1") as ScanProcessResult.Ready
        val draft = result.draft
        assertEquals("SUPER 99 EL DORADO", draft.merchantDisplayName)
        assertEquals(0, BigDecimal("84.25").compareTo(draft.amount))
        assertFalse(draft.isAmountEditable)
        assertTrue(draft.canSplitByCategory)
        assertTrue(draft.isSplitting)
        assertEquals(TransactionCategory.GROCERIES, draft.category)
    }

    @Test
    fun lecturaFallidaDejaElMontoParaEscribir() = runBlocking {
        val result = model(FakeDgiBackend(lookupOutcome = DgiLookupOutcome.Failed)).scanAndLookup(DgiFixtures.QR, "u1") as ScanProcessResult.Ready
        assertTrue(result.draft.isAmountEditable)
        assertEquals("", result.draft.amountText)
        assertEquals("Súper 99", result.draft.merchantDisplayName)
    }

    @Test
    fun confirmarSeparaUnGastoPorCategoria() = runBlocking {
        val backend = FakeDgiBackend()
        val model = model(backend)
        val draft = DgiFixtures.draft()
        model.confirmScan(draft, "u1", "acc-1", draft.amount)
        assertEquals(2, backend.added.size)
        assertEquals(0, BigDecimal("-84.25").compareTo(backend.added.sumOf { it.amount }))
        assertTrue(backend.added.all { it.accountId == "acc-1" && it.occurredAt == DgiFixtures.T0 })
        // La factura se une al gasto más grande (Supermercado, el primero).
        assertEquals("tx-new-1", backend.addedReceipts.single().transactionId)
        assertEquals(1, model.receipts.size)
    }

    @Test
    fun confirmarSinSepararCreaUnSoloGasto() = runBlocking {
        val backend = FakeDgiBackend()
        val draft = DgiFixtures.draft().copy(splitByCategory = false, category = TransactionCategory.FOOD)
        model(backend).confirmScan(draft, "u1", "acc-2", draft.amount)
        val added = backend.added.single()
        assertEquals("Comida", added.category)
        assertEquals("SUPER 99 EL DORADO", added.description)
        assertEquals(0, BigDecimal("-84.25").compareTo(added.amount))
    }

    @Test
    fun confirmarConGastoEnlazadoAjustaElMontoYNoCreaOtro() = runBlocking {
        val backend = FakeDgiBackend()
        val linked = DgiFixtures.transaction("tx-linked", "-80.00")
        val draft = DgiFixtures.draft().copy(linkedTransaction = linked, splitByCategory = false)
        model(backend).confirmScan(draft, "u1", "acc-1", draft.amount)
        assertTrue(backend.added.isEmpty())
        assertEquals("tx-linked", backend.updated.single().first.id)
        assertEquals("tx-linked", backend.addedReceipts.single().transactionId)
    }

    @Test
    fun confirmarFusionadoUsaElCandidato() = runBlocking {
        val backend = FakeDgiBackend()
        val draft = DgiFixtures.draft(DgiLookupOutcome.Failed).copy(amountText = "84.25", mergeCandidate = DgiFixtures.transaction("tx-dup"), mergeWithCandidate = true)
        model(backend).confirmScan(draft, "u1", "acc-1", draft.amount)
        assertTrue(backend.added.isEmpty())
        assertEquals("tx-dup", backend.addedReceipts.single().transactionId)
    }

    @Test
    fun sinMontoTambienSeGuardaEnCero() = runBlocking {
        val backend = FakeDgiBackend()
        val draft = DgiFixtures.draft(DgiLookupOutcome.Manual(null))
        model(backend).confirmScan(draft, "u1", "acc-1", draft.amount)
        assertEquals(0, BigDecimal.ZERO.compareTo(backend.added.single().amount))
        assertEquals("Súper 99", backend.added.single().description)
    }

    @Test
    fun borrarQuitaDeLaListaYSiFallaAvisa() = runBlocking {
        val backend = FakeDgiBackend(receipts = mutableListOf(DgiFixtures.receipt("r1", DgiReceiptStatus.PENDIENTE), DgiFixtures.receipt("r2", DgiReceiptStatus.CONFIRMADA)))
        val model = model(backend)
        model.refresh("u1")
        model.delete(model.receipts.first())
        assertEquals(listOf("r2"), model.receipts.map { it.id })
        assertNull(model.errorMessage)
        backend.failDelete = true
        model.delete(model.receipts.first())
        assertEquals(1, model.receipts.size)
        assertTrue(model.errorMessage!!.startsWith("No se pudo borrar"))
    }

    @Test
    fun duplicadoBloqueaGuardar() {
        val draft = DgiFixtures.draft(DgiLookupOutcome.Duplicate("Esta factura ya la registró otra persona.", mine = false))
        assertTrue(draft.isDuplicate)
    }

    @Test
    fun filtroDeComprasNormalizaTildesYMayusculas() {
        val products = app.monavi.core.dgi.PurchaseComparison.group(
            listOf(
                app.monavi.data.model.Purchase("LECHE Entera 1L", "Súper 99", 1.0, 1.25),
                app.monavi.data.model.Purchase("Café molido", "Riba Smith", 1.0, 6.10),
            ),
        )
        assertEquals(listOf("cafe molido"), filterProducts(products, "CAFÉ").map { it.key })
        assertEquals(2, filterProducts(products, "  ").size)
    }

    @Test
    fun textoParaCompartirUsaGooglePlay() {
        val summary = app.monavi.data.model.InvoiceMonthSummary("2026-11", 12, 410.5, 840, 5)
        val text = invoiceShareText(summary, isCurrent = true, code = "ANA123")
        assertTrue(text.startsWith("Este mes gané $8.40 de cashback con mis facturas 💸"))
        assertTrue(text.contains("play.google.com"))
        assertFalse(text.contains("apps.apple.com"))
        assertEquals("Noviembre", app.monavi.core.dgi.InvoiceMonthSummaryText.monthName("2026-11").swiftCapitalized())
    }
}
