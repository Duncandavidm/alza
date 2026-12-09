package app.monavi.system.bankalerts

import app.monavi.core.KeyValueStore
import app.monavi.core.MonAviStores
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.time.Clock

/**
 * Preferencias de "Movimientos del banco" en el dispositivo (logica pura, con
 * almacen y reloj inyectados):
 * - las apps permitidas que la persona apagó (por defecto se escuchan todas);
 * - "Anotar mis pagos automáticamente" (misma clave que iOS);
 * - las huellas de los avisos ya leídos, para no contar dos veces el mismo.
 *
 * Nunca se guarda el texto de un aviso: solo un SHA-256 de él.
 */
class BankAlertsPrefs(
    private val store: KeyValueStore = MonAviStores.standard,
    private val clock: Clock = Clock.systemUTC(),
) {
    // MARK: - Apps que se escuchan

    /** Paquetes permitidos que la persona apagó en "Apps que MonAvi escucha". */
    val disabledPackages: Set<String>
        get() = store.getString(DISABLED_PACKAGES_KEY)
            ?.let { runCatching { json.decodeFromString(stringList, it) }.getOrNull() }
            ?.toSet() ?: emptySet()

    fun setListening(packageName: String, enabled: Boolean) {
        val updated = if (enabled) disabledPackages - packageName else disabledPackages + packageName
        store.putString(DISABLED_PACKAGES_KEY, json.encodeToString(stringList, updated.sorted()))
    }

    /** true si hay que leer las notificaciones de esa app: esta en la lista y no se apagó. */
    fun isListening(packageName: String?): Boolean =
        BankAppAllowlist.isAllowed(packageName) && packageName !in disabledPackages

    // MARK: - Billetera

    /** Pagar con la billetera anota el gasto solo (por defecto sí, como iOS). */
    var walletAutoRegister: Boolean
        get() = store.getBoolean(WALLET_AUTO_REGISTER_KEY) ?: true
        set(value) = store.putBoolean(WALLET_AUTO_REGISTER_KEY, value)

    // MARK: - Avisos ya leídos

    /**
     * true la primera vez que llega este aviso; false si ya se leyó en las
     * últimas [FINGERPRINT_TTL_SECONDS] (Android vuelve a entregar la misma
     * notificación cuando la app la actualiza o cuando el servicio se reconecta).
     * La huella es el SHA-256 de la app, la hora del aviso (`Notification.when`)
     * y el texto, así dos compras iguales a distinta hora cuentan como dos.
     */
    fun markSeen(packageName: String, postedAtMillis: Long, text: String): Boolean {
        val now = clock.millis()
        val fingerprint = fingerprint(packageName, postedAtMillis, text)
        val seen = seenMap().filterValues { now - it < FINGERPRINT_TTL_SECONDS * 1000 }.toMutableMap()
        val isNew = fingerprint !in seen
        seen[fingerprint] = now
        // Solo las mas recientes, para que no crezca sin fin.
        val trimmed = seen.entries.sortedByDescending { it.value }.take(MAX_FINGERPRINTS).associate { it.key to it.value }
        store.putString(SEEN_KEY, json.encodeToString(seenSerializer, trimmed))
        return isNew
    }

    private fun seenMap(): Map<String, Long> =
        store.getString(SEEN_KEY)?.let { runCatching { json.decodeFromString(seenSerializer, it) }.getOrNull() } ?: emptyMap()

    /** Al cerrar sesión: se olvidan las huellas (las apps elegidas son del teléfono y se quedan). */
    fun clearSeen() = store.remove(SEEN_KEY)

    companion object {
        const val DISABLED_PACKAGES_KEY = "monavi.bankAlerts.disabledPackages"
        /** La misma clave que `DetectedMovementActions.walletAutoRegisterKey` de iOS. */
        const val WALLET_AUTO_REGISTER_KEY = "monavi.walletAutoRegister"
        const val SEEN_KEY = "monavi.bankAlerts.seen"
        const val FINGERPRINT_TTL_SECONDS = 24L * 3600
        const val MAX_FINGERPRINTS = 200

        private val json = Json { ignoreUnknownKeys = true }
        private val stringList = ListSerializer(String.serializer())
        private val seenSerializer = MapSerializer(String.serializer(), Long.serializer())

        fun fingerprint(packageName: String, postedAtMillis: Long, text: String): String {
            val normalized = text.trim().replace(Regex("\\s+"), " ")
            val digest = MessageDigest.getInstance("SHA-256").digest("$packageName|$postedAtMillis|$normalized".toByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
