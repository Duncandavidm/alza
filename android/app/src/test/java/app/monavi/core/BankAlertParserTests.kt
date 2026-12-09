package app.monavi.core

import app.monavi.core.bankalerts.BankAlertParser
import app.monavi.core.bankalerts.DetectedMovement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * Avisos del banco (Atajos: Notificación, Mensaje o Correo) → movimiento
 * por confirmar. Mismos casos que el prototipo con que se armaron las reglas.
 */
class BankAlertParserTests {
    @Before
    fun setUp() = resetCountry()

    private fun assertParsed(text: String, amount: BigDecimal, income: Boolean, counterpart: String?, last4: String?) {
        val parsed = BankAlertParser.parse(text) ?: return fail("No se leyó: $text")
        assertDec(amount, parsed.amount, text)
        assertEquals(text, income, parsed.isIncome)
        assertEquals(text, counterpart, parsed.counterpart)
        assertEquals(text, last4, parsed.last4)
    }

    @Test
    fun testCompraConTarjeta() {
        assertParsed("Banco General: Compra por B/.12.40 en CAFE LA ESQUINA con tarjeta terminada en 4021 el 24/11 10:32.",
            amount = d("12.40"), income = false, counterpart = "Cafe La Esquina", last4 = "4021")
        assertParsed("BAC: Se realizó un consumo de USD 86.20 en SUPER 99 VIA ESPANA con su tarjeta ****1234.",
            amount = d("86.20"), income = false, counterpart = "Super 99 Via Espana", last4 = "1234")
        assertParsed("Comercio: AMAZON MKTPLACE, monto 23.99 USD, tarjeta xxxx9876",
            amount = d("23.99"), income = false, counterpart = "Amazon Mktplace", last4 = "9876")
        assertParsed("Compra aprobada: $9.50, Heladeria Brisa. Tarjeta final 4021",
            amount = d("9.50"), income = false, counterpart = null, last4 = "4021")
    }

    /** Colombia (1.0.6): "$85.900,00" y "$120.000" son miles, no centavos. */
    @Test
    fun testAvisosEnPesosColombianos() {
        assertParsed("Bancolombia le informa Compra por $85.900,00 en EXITO LAURELES 25/11/2026 14:32. T.Cred *4321",
            amount = d(85900), income = false, counterpart = "Exito Laureles", last4 = "4321")
        assertParsed("Nequi: Recibiste $120.000 de MARIA GOMEZ",
            amount = d(120000), income = true, counterpart = "Maria Gomez", last4 = null)
        assertParsed("Pagaste 45.000 pesos en Rappi con tu tarjeta terminada en 7788",
            amount = d(45000), income = false, counterpart = "Rappi", last4 = "7788")
        assertParsed("Davivienda: Retiro por COP 200.000 en cajero",
            amount = d(200000), income = false, counterpart = null, last4 = null)
    }

    @Test
    fun testPagosYRetiros() {
        assertParsed("Pagaste $15.75 a Farmacia Arrocha con Yappy",
            amount = d("15.75"), income = false, counterpart = "Farmacia Arrocha", last4 = null)
        assertParsed("Retiro en cajero por B/. 100.00 tarjeta *5678",
            amount = d(100), income = false, counterpart = null, last4 = "5678")
        assertParsed("Se debitó B/.30.00 de tu cuenta por pago de Luz ENSA",
            amount = d(30), income = false, counterpart = null, last4 = null)
    }

    @Test
    fun testIngresos() {
        assertParsed("Te enviaron $800.000. Entra a tu app y revisa tu saldo.",
            amount = d(800_000), income = true, counterpart = null, last4 = null)
        assertParsed("Recibiste $25.00 de Juan Perez por Yappy",
            amount = d(25), income = true, counterpart = "Juan Perez", last4 = null)
        assertParsed("Depósito de $1,250.00 acreditado a su cuenta ...4321",
            amount = d(1250), income = true, counterpart = null, last4 = "4321")
        assertParsed("Te enviaron plata por Bre-B: $45.000 de Maria Lopez",
            amount = d(45_000), income = true, counterpart = "Maria Lopez", last4 = null)
    }

    @Test
    fun testIgnoraLoQueNoEsUnMovimiento() {
        assertNull(BankAlertParser.parse("Tu código de verificación es 123456. No lo compartas."))
        assertNull(BankAlertParser.parse("Transacción rechazada por $50.00 en AMAZON"))
        assertNull(BankAlertParser.parse("Gana $50 en tu próxima compra con nuestra promo"))
        assertNull(BankAlertParser.parse("Ingresaste a tu Banca en Línea el 24/11."))
        assertNull(BankAlertParser.parse("Tu tarjeta 4021 vence pronto"))
        assertNull(BankAlertParser.parse(""))
    }

    @Test
    fun testNumeros() {
        assertDec(1250, BankAlertParser.parseNumber("1,250.00"))
        assertDec(800_000, BankAlertParser.parseNumber("800.000"))
        assertDec(d("12.40"), BankAlertParser.parseNumber("12,40"))
        assertDec(d("12.4"), BankAlertParser.parseNumber("12.4"))
        assertDec(d("1234567.89"), BankAlertParser.parseNumber("1.234.567,89"))
    }

    @Test
    fun testTextoDeLaNotificacion() {
        val movement = DetectedMovement(
            id = UUID.randomUUID().toString(), amount = d("12.40"), isIncome = false,
            counterpart = "Café La Esquina", last4 = "4021", source = null,
            detectedAt = Instant.now(), possibleDuplicate = false,
        )
        assertEquals("Pago detectado", movement.notificationTitle)
        assertTrue(movement.notificationBody.startsWith("Café La Esquina · "))
        assertTrue(movement.notificationBody.endsWith(" (•4021)"))
        assertFalse(movement.isSmallExpense)
        assertDec(d("-12.40"), movement.signedAmount)
    }
}
