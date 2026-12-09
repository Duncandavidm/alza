package app.monavi.system.bankalerts

import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.assertDec
import app.monavi.core.bankalerts.DetectedMovementStore
import app.monavi.core.resetCountry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * Notificaciones reales (en español, con dólares y pesos colombianos) de las
 * apps permitidas → movimiento por confirmar; lo que no está en la lista o no
 * es un movimiento se ignora; el mismo aviso no se cuenta dos veces.
 */
class BankNotificationReaderTests {
    private val now = Instant.parse("2026-12-09T15:30:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private lateinit var store: InMemoryKeyValueStore
    private lateinit var prefs: BankAlertsPrefs

    private val bgeneral = "com.bgeneral"
    private val bancolombia = "co.com.bancolombia.personas.superapp"
    private val nequi = "com.nequi.MobileApp"
    private val yappy = "com.yappy"
    private val wallet = "com.google.android.apps.walletnfcrel"

    @Before
    fun setUp() {
        resetCountry()
        store = InMemoryKeyValueStore()
        prefs = BankAlertsPrefs(store, clock)
    }

    private fun read(pkg: String, title: String?, text: String?, source: String? = "Banco") =
        BankNotificationReader.read(BankNotification(pkg, title, text, postedAt = now), prefs, source) { "id-1" }

    // MARK: - Lista de apps permitidas

    @Test
    fun ignoraAppsQueNoEstanEnLaLista() {
        // Un aviso con monto y "compra" de una app de mensajería o de compras: ni se lee.
        assertNull(read("com.whatsapp", "Mamá", "Compra por B/.12.40 en CAFE LA ESQUINA"))
        assertNull(read("com.android.messaging", "Banco", "Compra por $9.50 en Super 99"))
        assertNull(read("app.monavi", "Pago detectado", "Compra por $9.50 en Super 99"))
        assertFalse(BankAppAllowlist.isAllowed(null))
        assertFalse(BankAppAllowlist.isAllowed("com.bgeneral.fake"))
        assertFalse(BankAppAllowlist.isAllowed("COM.BGENERAL"))
    }

    @Test
    fun laListaNoTieneRepetidosYTieneBilletera() {
        val packages = BankAppAllowlist.apps.map { it.packageName }
        assertEquals(packages.size, packages.toSet().size)
        assertTrue(BankAppAllowlist.isWallet(wallet))
        assertFalse(BankAppAllowlist.isWallet(bgeneral))
        assertTrue(BankAppAllowlist.apps.any { it.region == BankAppRegion.PANAMA })
        assertTrue(BankAppAllowlist.apps.any { it.region == BankAppRegion.COLOMBIA })
        packages.forEach { assertTrue(it, Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$").matches(it)) }
    }

    @Test
    fun laAppApagadaNoSeLee() {
        val text = "Compra por B/.12.40 en CAFE LA ESQUINA con tarjeta terminada en 4021"
        assertNotNull(read(bgeneral, "Banco General", text))
        prefs.setListening(bgeneral, false)
        assertFalse(prefs.isListening(bgeneral))
        assertNull(read(bgeneral, "Banco General", text))
        // Las demás siguen.
        assertTrue(prefs.isListening(bancolombia))
        prefs.setListening(bgeneral, true)
        assertNotNull(read(bgeneral, "Banco General", text))
        assertEquals(emptySet<String>(), prefs.disabledPackages)
    }

    /** Cada paquete de la lista tiene su `<package>` en `<queries>` (para ver si está instalada y su nombre). */
    @Test
    fun manifestQueriesCoverAllowlist() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val missing = BankAppAllowlist.apps.map { it.packageName }.filter { "<package android:name=\"$it\" />" !in manifest }
        assertTrue("Faltan en <queries> del AndroidManifest.xml: $missing", missing.isEmpty())
    }

    // MARK: - Avisos del banco

    @Test
    fun leeCompraEnDolaresDePanama() {
        val movement = read(bgeneral, "Banco General", "Compra por B/.12.40 en CAFE LA ESQUINA con tarjeta terminada en 4021 el 09/12 10:32.")!!
        assertDec("12.40", movement.amount)
        assertFalse(movement.isIncome)
        assertEquals("Cafe La Esquina", movement.counterpart)
        assertEquals("4021", movement.last4)
        assertEquals("Banco", movement.source)
        assertEquals(now, movement.detectedAt)
        assertEquals("id-1", movement.id)
    }

    @Test
    fun leeCompraEnPesosColombianos() {
        val movement = read(bancolombia, "Bancolombia", "Compra por $85.900,00 en EXITO LAURELES 09/12/2026 14:32. T.Cred *4321")!!
        assertDec(85900, movement.amount)
        assertFalse(movement.isIncome)
        assertEquals("Exito Laureles", movement.counterpart)
        assertEquals("4321", movement.last4)
    }

    @Test
    fun leeDineroRecibido() {
        val nequiIn = read(nequi, "Nequi", "Recibiste $120.000 de MARIA GOMEZ")!!
        assertDec(120000, nequiIn.amount)
        assertTrue(nequiIn.isIncome)
        assertEquals("Maria Gomez", nequiIn.counterpart)

        val yappyIn = read(yappy, null, "Recibiste $25.00 de Juan Perez por Yappy")!!
        assertDec(25, yappyIn.amount)
        assertTrue(yappyIn.isIncome)
        assertEquals("Juan Perez", yappyIn.counterpart)
    }

    @Test
    fun usaElTextoLargoSiLoHay() {
        val movement = BankNotificationReader.read(
            BankNotification(
                bgeneral,
                title = "Banco General",
                text = "Compra por B/.86.20…",
                bigText = "BAC: Se realizó un consumo de USD 86.20 en SUPER 99 VIA ESPANA con su tarjeta ****1234.",
                postedAt = now,
            ),
            prefs,
        )!!
        assertDec("86.20", movement.amount)
        assertEquals("Super 99 Via Espana", movement.counterpart)
        assertEquals("1234", movement.last4)
    }

    @Test
    fun ignoraCodigosPromocionesYRechazos() {
        assertNull(read(bgeneral, "Banco General", "Tu código de verificación es 482910. No lo compartas."))
        assertNull(read(bancolombia, "Bancolombia", "Gana hasta $50.000 de cashback en tus compras de diciembre"))
        assertNull(read(nequi, "Nequi", "Tu compra por $45.000 en RAPPI fue rechazada"))
        assertNull(read(bgeneral, "Banco General", "Tienes un nuevo mensaje en tu buzón"))
        // Sin moneda no hay monto (puede ser una fecha o la tarjeta).
        assertNull(read(bgeneral, "Banco General", "Compra en Super 99 con tarjeta 4021 el 09/12"))
    }

    // MARK: - Billetera (pagar con el teléfono)

    @Test
    fun leePagoConLaBilletera() {
        val movement = read(wallet, "Café La Esquina", "US$12.40 con Visa •••• 4021", source = "ignorado")!!
        assertDec("12.40", movement.amount)
        assertFalse(movement.isIncome)
        assertEquals("Café La Esquina", movement.counterpart)
        assertEquals("Visa •••• 4021", movement.cardName)
        assertEquals("4021", movement.last4)
        assertEquals(BankNotificationReader.WALLET_SOURCE, movement.source)
    }

    @Test
    fun leePagoConLaBilleteraEnPesosYEnIngles() {
        val cop = read(wallet, "EXITO LAURELES", "$85.900 con Mastercard ••1234")!!
        assertDec(85900, cop.amount)
        assertEquals("Exito Laureles", cop.counterpart)
        assertEquals("1234", cop.last4)

        val english = read(wallet, "Corner Cafe", "$4.50 with Visa •••• 9876")!!
        assertDec("4.50", english.amount)
        assertEquals("Corner Cafe", english.counterpart)
        assertEquals("Visa •••• 9876", english.cardName)

        // El comercio en el texto cuando el título es la billetera.
        val inText = read(wallet, "Google Wallet", "Pagaste US$7.25 en Farmacia Arrocha con tarjeta azul")!!
        assertDec("7.25", inText.amount)
        assertEquals("Farmacia Arrocha", inText.counterpart)
        assertEquals("tarjeta azul", inText.cardName)
        assertNull(inText.last4)
    }

    @Test
    fun billeteraIgnoraAvisosQueNoSonPagos() {
        assertNull(read(wallet, "Tarjeta de transporte", "Saldo bajo: te quedan $1.50"))
        assertNull(read(wallet, "Visa •••• 4021", "Tu tarjeta está lista para usar"))
        assertNull(read(wallet, "Pase de abordar", "Tu vuelo sale a las 10:30 por la puerta 12"))
        assertNull(read(wallet, "Café La Esquina", "El pago de $12.40 fue rechazado"))
    }

    @Test
    fun billeteraReembolsoEsIngreso() {
        val refund = read(wallet, "Super 99", "Reembolso de US$9.99 a Visa •••• 4021")!!
        assertTrue(refund.isIncome)
        assertDec("9.99", refund.amount)
    }

    // MARK: - Repetidos

    @Test
    fun elMismoAvisoSoloCuentaUnaVez() {
        val text = "Compra por B/.12.40 en CAFE LA ESQUINA"
        val postedAt = now.toEpochMilli()
        assertTrue(prefs.markSeen(bgeneral, postedAt, text))
        // Android lo vuelve a entregar (la app lo actualizó o el servicio se reconectó).
        assertFalse(prefs.markSeen(bgeneral, postedAt, text))
        assertFalse(prefs.markSeen(bgeneral, postedAt, "  Compra por  B/.12.40 en CAFE LA ESQUINA "))
        // Otra compra igual a otra hora, u otra app: sí cuenta.
        assertTrue(prefs.markSeen(bgeneral, postedAt + 60_000, text))
        assertTrue(prefs.markSeen(bancolombia, postedAt, text))
        // Solo se guardan huellas, nunca el texto.
        val saved = store.getString(BankAlertsPrefs.SEEN_KEY)!!
        assertFalse(saved.contains("CAFE"))
    }

    @Test
    fun laHuellaVencePasadoUnDia() {
        val text = "Compra por B/.12.40 en CAFE LA ESQUINA"
        assertTrue(prefs.markSeen(bgeneral, 1L, text))
        val later = BankAlertsPrefs(store, Clock.fixed(now.plusSeconds(BankAlertsPrefs.FINGERPRINT_TTL_SECONDS + 1), ZoneOffset.UTC))
        assertTrue(later.markSeen(bgeneral, 1L, text))
    }

    @Test
    fun elMismoMovimientoDeDosAppsSeGuardaUnaVez() {
        val movements = DetectedMovementStore(store, clock)
        val fromBank = read(bgeneral, "Banco General", "Compra por B/.12.40 en CAFE LA ESQUINA con tarjeta terminada en 4021")!!
        val fromWallet = BankNotificationReader.read(
            BankNotification(wallet, "Café La Esquina", "US$12.40 con Visa •••• 4021", postedAt = now.plusSeconds(20)),
            prefs,
        ) { "id-2" }!!
        assertTrue(movements.add(fromBank))
        // Mismo monto, misma tarjeta (4021) y pocos minutos después: es el mismo pago.
        assertFalse(movements.add(fromWallet))
        assertEquals(1, movements.pending.size)
        // Otra tarjeta sí es otro movimiento.
        val otherCard = read(bgeneral, "Banco General", "Compra por B/.12.40 en CAFE LA ESQUINA con tarjeta terminada en 9999")!!
            .copy(id = "id-3")
        assertTrue(movements.add(otherCard))
    }
}
