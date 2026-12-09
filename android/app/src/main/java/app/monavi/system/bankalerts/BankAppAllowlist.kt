package app.monavi.system.bankalerts

// Lista de apps cuyas notificaciones MonAvi puede leer (Android). Logica pura:
// sin android.*, para probarla en la JVM. Ver README.md de este paquete.

/** Que tipo de app es: cambia como se lee su notificacion. */
enum class BankAppKind {
    /** Billetera del telefono (pagar acercando el telefono): cada aviso con monto es un pago. */
    WALLET,

    /** App de banco o de pagos: el aviso se lee con BankAlertParser (compra, pago, dinero recibido). */
    BANK,
}

/** País donde se usa la app (solo para ordenar la lista; se escuchan todas). */
enum class BankAppRegion { ANY, PANAMA, COLOMBIA }

/** Una app permitida. Solo el paquete: el nombre visible lo da el sistema (PackageManager). */
data class BankApp(val packageName: String, val kind: BankAppKind, val region: BankAppRegion)

/**
 * La UNICA lista de apps permitidas. Para agregar o quitar un banco, se edita
 * solo aqui (y su `<package>` en `<queries>` del AndroidManifest.xml, que la
 * prueba `BankAppAllowlistTests.manifestQueriesCoverAllowlist` revisa).
 *
 * Cualquier notificacion de una app que no este aqui se ignora sin leer su
 * contenido.
 */
object BankAppAllowlist {
    val apps: List<BankApp> = listOf(
        // Billeteras (pagar con el telefono): el equivalente de "Apple Pay se anota solo".
        BankApp("com.google.android.apps.walletnfcrel", BankAppKind.WALLET, BankAppRegion.ANY),
        BankApp("com.samsung.android.spay", BankAppKind.WALLET, BankAppRegion.ANY),

        // Panamá: bancos y apps de pago.
        BankApp("com.bgeneral", BankAppKind.BANK, BankAppRegion.PANAMA),
        BankApp("com.banistmo.transaccional.personas", BankAppKind.BANK, BankAppRegion.PANAMA),
        BankApp("net.bac.sbe.android", BankAppKind.BANK, BankAppRegion.PANAMA),
        BankApp("com.bac.bancamovil", BankAppKind.BANK, BankAppRegion.PANAMA),
        BankApp("pa.com.cajadeahorros.personalapp", BankAppKind.BANK, BankAppRegion.PANAMA),
        BankApp("pa.com.banconal.mobile", BankAppKind.BANK, BankAppRegion.PANAMA),
        BankApp("pa.com.globalbank.mobile", BankAppKind.BANK, BankAppRegion.PANAMA),
        BankApp("com.banesco.banescomovilpa.tcmbpa.android", BankAppKind.BANK, BankAppRegion.PANAMA),
        BankApp("com.credicorpbank.credicorp", BankAppKind.BANK, BankAppRegion.PANAMA),
        BankApp("com.stgeorgesbankp.app", BankAppKind.BANK, BankAppRegion.PANAMA),
        BankApp("pa.com.aliado.app", BankAppKind.BANK, BankAppRegion.PANAMA),
        BankApp("com.yappy", BankAppKind.BANK, BankAppRegion.PANAMA),

        // Colombia: bancos y apps de pago.
        BankApp("co.com.bancolombia.personas.superapp", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("com.nequi.MobileApp", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("com.davivienda.daviviendaapp", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("com.davivienda.daviplataapp", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("com.bancodebogota.bancamovil", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("co.com.bbva.mb", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("com.grupoavaloc1.bancamovil", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("com.grupoavalpo.bancamovil", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("com.grupoavalav1.bancamovil", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("eu.netinfo.colpatria.system", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("com.bcs.retail", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("co.com.lulobank.production", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("co.com.bancofalabella.mobile.omc", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("com.nu.production", BankAppKind.BANK, BankAppRegion.COLOMBIA),
        BankApp("com.mercadopago.wallet", BankAppKind.BANK, BankAppRegion.COLOMBIA),
    )

    private val byPackage: Map<String, BankApp> = apps.associateBy { it.packageName }

    /** La app permitida con ese paquete (comparacion exacta, como los nombres de paquete de Android). */
    fun app(packageName: String?): BankApp? = packageName?.let { byPackage[it] }

    fun isAllowed(packageName: String?): Boolean = app(packageName) != null

    fun isWallet(packageName: String?): Boolean = app(packageName)?.kind == BankAppKind.WALLET
}
