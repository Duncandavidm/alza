package app.monavi.core.bankalerts

import app.monavi.core.KeyValueStore
import app.monavi.core.L
import app.monavi.core.MonAviStores
import app.monavi.core.MoneyFormat
import app.monavi.core.foldedLowercase
import app.monavi.core.localizedCaseInsensitiveCompare
import app.monavi.core.swiftCapitalized
import app.monavi.core.trimSwift
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.util.Locale

// Port de MonAvi/Core/BankAlerts/DetectedMovementStore.swift

private object PlainDecimalSerializer : KSerializer<BigDecimal> {
    override val descriptor = PrimitiveSerialDescriptor("PlainDecimal", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: BigDecimal) = encoder.encodeString(value.toPlainString())
    override fun deserialize(decoder: Decoder): BigDecimal = BigDecimal(decoder.decodeString())
}

private object EpochMillisSerializer : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("EpochMillis", PrimitiveKind.LONG)
    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeLong(value.toEpochMilli())
    override fun deserialize(decoder: Decoder): Instant = Instant.ofEpochMilli(decoder.decodeLong())
}

/**
 * Un movimiento detectado en un aviso del banco que espera que el usuario lo
 * confirme. Solo se guardan los datos leidos, nunca el texto del aviso.
 */
@Serializable
data class DetectedMovement(
    val id: String,
    @Serializable(with = PlainDecimalSerializer::class) val amount: BigDecimal,
    val isIncome: Boolean,
    val counterpart: String? = null,
    val last4: String? = null,
    /** App o banco de donde vino el aviso, si el atajo lo manda. */
    val source: String? = null,
    @Serializable(with = EpochMillisSerializer::class) val detectedAt: Instant,
    /** Ya habia un movimiento igual (mismo monto, pocos minutos antes). */
    val possibleDuplicate: Boolean,
    /** Cuenta elegida en la automatizacion, si la hay. */
    val accountId: String? = null,
    /** Comercio aliado donde se pago (para recordar escanear la factura). */
    val partnerName: String? = null,
    /** Tarjeta de Wallet con la que se pago, ej. "Tarjeta azul". 1.1.2. */
    val cardName: String? = null,
) {
    /** Con que se recuerda la cuenta de esta tarjeta: los 4 digitos o el nombre de la tarjeta. */
    val cardKey: String? get() = DetectedMovementStore.cardKey(last4, cardName)

    /** "•4021" o "Tarjeta azul", para mostrar. */
    val cardLabel: String?
        get() {
            if (last4 != null) return "•$last4"
            val name = cardName?.trimSwift() ?: ""
            return name.ifEmpty { null }
        }

    /** "Café La Esquina", o "Compra" / "Dinero recibido" si el aviso no trae el nombre. */
    val title: String
        get() {
            if (!counterpart.isNullOrEmpty()) return counterpart
            return if (isIncome) L("Dinero recibido") else L("Compra")
        }

    val signedAmount: BigDecimal get() = if (isIncome) amount.abs() else amount.abs().negate()

    val amountText: String get() = (if (isIncome) "+" else "−") + MoneyFormat.appCurrency(amount.abs())

    /** "Pago detectado" / "Ingreso detectado". */
    val notificationTitle: String get() = if (isIncome) L("Ingreso detectado") else L("Pago detectado")

    /** "Café La Esquina · $12.40 (•4021)". */
    val notificationBody: String
        get() {
            var body = "$title · ${MoneyFormat.appCurrency(amount.abs())}"
            cardLabel?.let { body += " ($it)" }
            return body
        }

    /** Gasto chico (hasta $10): "gasto hormiga". */
    val isSmallExpense: Boolean get() = !isIncome && amount.abs() <= BigDecimal.TEN
}

/**
 * Movimientos por confirmar, guardados en el dispositivo (almacen y reloj
 * inyectados). Los formatos guardados son propios de Android.
 */
class DetectedMovementStore(
    private val store: KeyValueStore = MonAviStores.standard,
    private val clock: Clock = Clock.systemUTC(),
) {
    var pending: List<DetectedMovement> = emptyList()
        private set

    init { load() }

    fun load() {
        val decoded = store.getString(STORAGE_KEY)?.let {
            runCatching { json.decodeFromString(ListSerializer(DetectedMovement.serializer()), it) }.getOrNull()
        }
        if (decoded == null) { pending = emptyList(); return }
        val cutoff = clock.instant().minusSeconds(MAX_AGE_SECONDS)
        pending = decoded.filter { it.detectedAt > cutoff }.sortedByDescending { it.detectedAt }
    }

    fun movement(id: String): DetectedMovement? {
        load()
        return pending.firstOrNull { it.id == id }
    }

    /** true si se agrego; false si ya habia uno igual por confirmar. */
    fun add(movement: DetectedMovement): Boolean {
        load()
        val isRepeat = pending.any {
            it.amount.compareTo(movement.amount) == 0 && it.isIncome == movement.isIncome &&
                (it.cardKey == null || movement.cardKey == null || it.cardKey == movement.cardKey) &&
                Math.abs(it.detectedAt.toEpochMilli() - movement.detectedAt.toEpochMilli()) < SAME_ALERT_WINDOW_SECONDS * 1000
        }
        if (isRepeat) return false
        pending = (listOf(movement) + pending).take(MAX_COUNT)
        save()
        return true
    }

    fun remove(id: String) {
        load()
        pending = pending.filter { it.id != id }
        save()
    }

    private fun save() {
        store.putString(STORAGE_KEY, json.encodeToString(ListSerializer(DetectedMovement.serializer()), pending))
    }

    /** Al cerrar sesion: borra lo pendiente y lo que se recordo de cada tarjeta. */
    fun clearAll() {
        pending = emptyList()
        store.remove(STORAGE_KEY)
        store.remove(CARD_ACCOUNTS_KEY)
        store.remove(CARD_NAMES_KEY)
    }

    // MARK: - Tarjeta → cuenta

    private fun map(key: String): MutableMap<String, String> =
        store.getString(key)?.let { runCatching { json.decodeFromString(stringMap, it) }.getOrNull() }?.toMutableMap() ?: mutableMapOf()

    private fun putMap(key: String, value: Map<String, String>) = store.putString(key, json.encodeToString(stringMap, value))

    /** La cuenta enlazada a esa tarjeta (la que eligio la ultima vez). */
    fun accountId(card: String?): String? {
        if (card == null) return null
        return map(CARD_ACCOUNTS_KEY)[card]
    }

    fun remember(card: String?, label: String?, accountId: String) {
        if (card == null) return
        putMap(CARD_ACCOUNTS_KEY, map(CARD_ACCOUNTS_KEY).also { it[card] = accountId.uppercase(Locale.ROOT) })
        if (!label.isNullOrEmpty()) putMap(CARD_NAMES_KEY, map(CARD_NAMES_KEY).also { it[card] = label })
    }

    fun forget(card: String) {
        putMap(CARD_ACCOUNTS_KEY, map(CARD_ACCOUNTS_KEY).also { it.remove(card) })
        putMap(CARD_NAMES_KEY, map(CARD_NAMES_KEY).also { it.remove(card) })
    }

    data class CardLink(val key: String, val label: String, val accountId: String) {
        val id: String get() = key
    }

    /** Las tarjetas enlazadas, para verlas y cambiarlas en Ajustes. */
    val cardLinks: List<CardLink>
        get() {
            val accounts = map(CARD_ACCOUNTS_KEY)
            val names = map(CARD_NAMES_KEY)
            return accounts.mapNotNull { (key, value) ->
                if (!UUID_PATTERN.matches(value)) return@mapNotNull null
                val label = names[key] ?: if (key.startsWith("wallet:")) key.drop(7).swiftCapitalized() else "•$key"
                CardLink(key, label, value)
            }.sortedWith { a, b -> localizedCaseInsensitiveCompare(a.label, b.label) }
        }

    companion object {
        const val STORAGE_KEY = "monavi.detectedMovements"
        const val CARD_ACCOUNTS_KEY = "monavi.detectedMovements.cardAccounts"
        /** Nombre visible de cada tarjeta recordada (clave → "Tarjeta azul"). */
        const val CARD_NAMES_KEY = "monavi.detectedMovements.cardNames"
        /** Los que nadie confirmo en dos semanas se descartan solos. */
        const val MAX_AGE_SECONDS = 14L * 24 * 3600
        const val MAX_COUNT = 50
        /** Dos avisos del mismo movimiento dentro de esta ventana cuentan como uno. */
        const val SAME_ALERT_WINDOW_SECONDS = 15L * 60

        private val json = Json { ignoreUnknownKeys = true }
        private val stringMap = MapSerializer(String.serializer(), String.serializer())
        private val UUID_PATTERN = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

        /** Los 4 digitos tal cual; una tarjeta de Wallet, por su nombre sin mayusculas ni tildes ("wallet:visa bac"). */
        fun cardKey(last4: String?, cardName: String?): String? {
            if (!last4.isNullOrEmpty()) return last4
            val name = (cardName ?: "").foldedLowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
            return if (name.isEmpty()) null else "wallet:$name"
        }
    }
}
