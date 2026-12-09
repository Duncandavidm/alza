package app.monavi.core

import app.monavi.core.dgi.CufeParser
import app.monavi.core.dgi.DgiResult
import app.monavi.core.dgi.DgiUrlParseError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CufeParserTests {
    /** Factura real de prueba (verificada contra un QR real de la DGI): el fixture canonico del modulo. */
    private val realURL = "https://dgi-fep.mef.gob.pa/Consultas/FacturasPorQR?chFE=FE0120000155719930-2-2022-6100022026110416079758690020316384200653&iAmb=1&digestValue=q+bMOXEF4T3AxQLH3qptmAlG5jwsF/pnrexgeK+mpPk=&jwt=eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJjaEZFIjoiRkUwMTIwMDAwMTU1NzE5OTMwLTItMjAyMi02MTAwMDIyMDI2MTEwNDE2MDc5NzU4NjkwMDIwMzE2Mzg0MjAwNjUzIiwiaUFtYiI6IjEiLCJkaWdlc3RWYWx1ZSI6InErYk1PWEVGNFQzQXhRTEgzcXB0bUFsRzVqd3NGL3BucmV4Z2VLK21wUGs9In0.5PHVyDKJtdGzC3f2kIIDRSG6eza88dGiF_nNtLmSs6I"

    @Test
    fun testFixtureReal() {
        val result = CufeParser.parse(realURL).get()

        assertEquals("01", result.fields.tipoDoc)
        assertEquals("2", result.fields.tipoContribuyente)
        assertEquals("155719930-2-2022", result.fields.ruc)
        assertEquals("61", result.fields.dv)
        assertEquals("0002", result.fields.sucursal)
        assertEquals("2026-11-04", result.fields.fechaISO)
        assertEquals("1607975869", result.fields.numeroDocumento)
        assertEquals("1", result.fields.ambiente)
        assertEquals("q+bMOXEF4T3AxQLH3qptmAlG5jwsF/pnrexgeK+mpPk=", result.digestValue)
    }

    @Test
    fun testPlusEnDigestValueNoSeVuelveEspacio() {
        val result = CufeParser.parse(realURL).get()
        val digest = result.digestValue
        assertNotNull(digest)
        assertTrue("el + se perdio (se convirtio en espacio u otra cosa): $digest", digest!!.contains("+"))
        assertFalse("el digestValue no deberia tener espacios", digest.contains(" "))
    }

    @Test
    fun testSitioDistintoALaDGI() {
        val url = realURL.replace("dgi-fep.mef.gob.pa", "evil.example.com")
        assertEquals(DgiResult.Failure(DgiUrlParseError.NOT_DGI_HOST), CufeParser.parse(url))
    }

    @Test
    fun testAmbienteDePruebasRechazado() {
        val url = realURL.replace("iAmb=1", "iAmb=2")
        assertEquals(DgiResult.Failure(DgiUrlParseError.NOT_PRODUCTION), CufeParser.parse(url))
    }

    @Test
    fun testJwtQueNoCoincideConLaURL() {
        val url = realURL.replace(
            "digestValue=q+bMOXEF4T3AxQLH3qptmAlG5jwsF/pnrexgeK+mpPk=",
            "digestValue=XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX=",
        )
        assertEquals(DgiResult.Failure(DgiUrlParseError.JWT_FIELD_MISMATCH), CufeParser.parse(url))
    }

    @Test
    fun testCufeDeLongitudIncorrecta() {
        val url = realURL.replace(
            "chFE=FE0120000155719930-2-2022-6100022026110416079758690020316384200653",
            "chFE=FE012000015571993",
        )
        assertEquals(DgiResult.Failure(DgiUrlParseError.CUFE_WRONG_LENGTH), CufeParser.parse(url))
    }

    @Test
    fun testFaltaUnParametro() {
        val url = realURL.replace("&jwt=", "&otraCosa=")
        assertEquals(DgiResult.Failure(DgiUrlParseError.MISSING_PARAMS), CufeParser.parse(url))
    }

    @Test
    fun testLinkCortoFacturasPorCUFE() {
        val url = "https://dgi-fep.mef.gob.pa/Consultas/FacturasPorCUFE/FE0120000155719930-2-2022-6100022026110416079758690020316384200653"
        val result = CufeParser.parse(url).get()
        assertEquals("155719930-2-2022", result.fields.ruc)
        assertNull(result.digestValue)
        assertNull(result.jwt)
    }

    @Test
    fun testLinkCortoConAmbienteDePruebasEmbebidoRechazado() {
        // Mismo CUFE del fixture pero con el digito de ambiente cambiado de "1" a "2".
        val cufe = "FE0120000155719930-2-2022-6100022026110416079758690020316384200653".toCharArray()
        val ambienteIndex = 2 + 2 + 1 + 20 + 1 + 2 + 4 + 8 + 10 + 3 + 2 // 55
        assertEquals('1', cufe[ambienteIndex])
        cufe[ambienteIndex] = '2'
        val url = "https://dgi-fep.mef.gob.pa/Consultas/FacturasPorCUFE/${String(cufe)}"
        assertEquals(DgiResult.Failure(DgiUrlParseError.NOT_PRODUCTION), CufeParser.parse(url))
    }
}
