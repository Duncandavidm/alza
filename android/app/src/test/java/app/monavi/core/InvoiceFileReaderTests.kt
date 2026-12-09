package app.monavi.core

import app.monavi.core.dgi.InvoiceFileReader
import app.monavi.core.dgi.InvoiceScanRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class InvoiceFileReaderTests {
    @Test
    fun testFindsQrLinkInText() {
        val text = "Consulte su factura en https://dgi-fep.mef.gob.pa/Consultas/FacturasPorQR?chFE=FE01&iAmb=1 gracias"
        assertEquals(
            "https://dgi-fep.mef.gob.pa/Consultas/FacturasPorQR?chFE=FE01&iAmb=1",
            InvoiceFileReader.payload(fromText = text),
        )
    }

    @Test
    fun testBuildsCufeLinkFromWrittenCufeWithSeparators() {
        val digits = "1234567890".repeat(6) + "1234"
        assertEquals(64, digits.length)
        val spaced = "CUFE: FE" + digits.take(20) + " " + digits.drop(20).take(20) + "-" + digits.drop(40) + "\nTotal"
        assertEquals(
            "https://dgi-fep.mef.gob.pa/Consultas/FacturasPorCUFE/FE$digits",
            InvoiceFileReader.payload(fromText = spaced),
        )
    }

    @Test
    fun testIgnoresTextWithoutInvoice() {
        assertNull(InvoiceFileReader.payload(fromText = "Hola, te mando la cotización. FE de erratas: 123"))
    }

    @Test
    fun testDgiLinkDetection() {
        assertTrue(InvoiceFileReader.isDgiLink("https://dgi-fep.mef.gob.pa/Consultas/FacturasPorQR?chFE=1"))
        assertFalse(InvoiceFileReader.isDgiLink("https://example.com/Consultas/x"))
    }
}

class InvoiceScanRequestTests {
    @Test
    fun testScanURL() {
        assertTrue(InvoiceScanRequest.isScanURL("monavi://scan"))
        assertTrue(InvoiceScanRequest.isScanURL("MonAvi://SCAN"))
        assertFalse(InvoiceScanRequest.isScanURL("monavi://otra"))
        assertFalse(InvoiceScanRequest.isScanURL("https://monavi.app/scan"))
    }

    @Test
    fun testRequestExpires() {
        val now = Instant.now()
        assertTrue(InvoiceScanRequest.isFresh(requestedAt = now.minusSeconds(30), now = now))
        assertFalse(InvoiceScanRequest.isFresh(requestedAt = now.minusSeconds(600), now = now))
    }
}
