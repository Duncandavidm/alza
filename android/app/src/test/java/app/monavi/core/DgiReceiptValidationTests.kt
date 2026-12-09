package app.monavi.core

import app.monavi.core.dgi.DgiReceiptValidation
import app.monavi.core.dgi.DgiReceiptValidation.CashbackTier
import app.monavi.core.dgi.DgiReceiptValidation.FreshnessResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class DgiReceiptValidationTests {
    private val panama = panamaCalendar

    private fun at(text: String): Instant =
        LocalDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")).atZone(PANAMA).toInstant()

    private fun check(fecha: String, on: String): FreshnessResult =
        DgiReceiptValidation.checkFreshness(fechaISO = fecha, now = at(on), calendar = panama)

    @Test
    fun testMismoDiaHastaTresDiasCashbackCompleto() {
        assertEquals(FreshnessResult.Ok(CashbackTier.FULL), check("2026-08-20", on = "2026-08-20 10:00"))
        assertEquals(FreshnessResult.Ok(CashbackTier.FULL), check("2026-08-17", on = "2026-08-20 23:30"))
    }

    @Test
    fun testDeCuatroASieteDiasMitad() {
        assertEquals(FreshnessResult.Ok(CashbackTier.HALF), check("2026-08-16", on = "2026-08-20 00:30"))
        assertEquals(FreshnessResult.Ok(CashbackTier.HALF), check("2026-08-13", on = "2026-08-20 10:00"))
    }

    @Test
    fun testMasDeSieteDiasDentroDelMesUnCuarto() {
        assertEquals(FreshnessResult.Ok(CashbackTier.QUARTER), check("2026-08-12", on = "2026-08-20 10:00"))
        assertEquals(FreshnessResult.Ok(CashbackTier.QUARTER), check("2026-08-01", on = "2026-08-31 22:00"))
    }

    @Test
    fun testMesAnteriorLosTresPrimerosDiasSinCashback() {
        assertEquals(FreshnessResult.Ok(CashbackTier.NONE), check("2026-08-31", on = "2026-09-01 08:00"))
        assertEquals(FreshnessResult.Ok(CashbackTier.NONE), check("2026-08-05", on = "2026-09-03 23:30"))
        // Enero acepta diciembre del año anterior.
        assertEquals(FreshnessResult.Ok(CashbackTier.NONE), check("2025-12-28", on = "2026-01-02 09:00"))
    }

    @Test
    fun testMesAnteriorDespuesDelDiaTresSeRechaza() {
        assertEquals(FreshnessResult.TooOld, check("2026-08-31", on = "2026-09-04 00:30"))
    }

    @Test
    fun testDosMesesAtrasSeRechaza() {
        assertEquals(FreshnessResult.TooOld, check("2026-07-31", on = "2026-09-01 08:00"))
    }

    @Test
    fun testFechaFuturaSeRechaza() {
        assertEquals(FreshnessResult.Future, check("2026-08-21", on = "2026-08-20 23:30"))
    }

    @Test
    fun testFechaMalFormadaSeRechaza() {
        assertEquals(FreshnessResult.InvalidDate, check("no-es-una-fecha", on = "2026-08-20 10:00"))
    }

    @Test
    fun testMultiplicadores() {
        assertEquals(1.0, CashbackTier.FULL.multiplier, 0.0)
        assertEquals(0.5, CashbackTier.HALF.multiplier, 0.0)
        assertEquals(0.25, CashbackTier.QUARTER.multiplier, 0.0)
        assertEquals(0.0, CashbackTier.NONE.multiplier, 0.0)
        assertNull(DgiReceiptValidation.tierMessage(CashbackTier.FULL))
        assertNotNull(DgiReceiptValidation.tierMessage(CashbackTier.NONE))
    }
}
