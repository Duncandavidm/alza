package app.monavi.data.model

import app.monavi.core.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Respuestas y cuerpos de las Edge Functions. OJO: en iOS estos structs no
// tienen CodingKeys y se (de)codifican con JSONEncoder/JSONDecoder por
// defecto, asi que las claves van en camelCase ("userId", "dueInfo"...).

/** Core/PaymentAdviceService.swift: orden entre deudas en "que pagar primero". */
enum class DebtPayoffStrategy(val raw: String) {
    AVALANCHE("avalanche"),
    SNOWBALL("snowball");

    val displayName: String
        get() = when (this) {
            AVALANCHE -> tr("Avalancha")
            SNOWBALL -> tr("Bola de nieve")
        }

    val explanation: String
        get() = when (this) {
            AVALANCHE -> tr("Primero la deuda con mayor tasa de interes — ahorras mas a largo plazo.")
            SNOWBALL -> tr("Primero la deuda con menor saldo — la liquidas rapido y ganas impulso.")
        }

    companion object {
        /** Clave de la preferencia guardada (UserDefaults en iOS). */
        const val STORAGE_KEY = "debtPayoffStrategy"

        fun fromRaw(raw: String?): DebtPayoffStrategy? = entries.firstOrNull { it.raw == raw }
    }
}

/** Un renglon de `prioritize-payments`. */
@Serializable
data class PaymentAdviceItem(
    val id: String,
    val source: String,
    val rank: Int,
    val reason: String,
    val name: String,
    val amount: Double,
    val dueInfo: String,
    val accountId: String,
    val movementType: String,
    val category: String? = null,
)

@Serializable
data class PaymentAdviceResponse(
    val hasAdvice: Boolean,
    val advice: String? = null,
    val items: List<PaymentAdviceItem>? = null,
)

/** Core/VoiceTransactionRecognizer.swift: resultado de `parse-voice-transaction`. */
@Serializable
data class ParsedVoiceTransaction(
    val amount: Double,
    val description: String,
    val movementType: MovementType,
    val category: String? = null,
    /** 1.1.2: "pagué la tarjeta $100" -> abre "Pagar tarjeta". */
    val debtPayment: Boolean? = null,
    val debtName: String? = null,
) {
    /** pago_proveedor -> gasto + Proveedores, transferencia -> gasto + Transferencias. Idempotente. */
    fun normalizedForQuickAdd(): ParsedVoiceTransaction {
        val (type, forced) = movementType.quickAddMapping
        forced ?: return this
        return ParsedVoiceTransaction(amount = amount, description = description, movementType = type, category = forced.raw)
    }
}

/** `ask-finances`: respuesta en lenguaje normal (+ total y desglose cuando pregunta por voz). */
@Serializable
data class AskFinancesResponse(
    val answer: String,
    val total: Double? = null,
    val breakdown: List<Item>? = null,
) {
    @Serializable
    data class Item(val category: String, val amount: Double)
}

/** Core/ExchangeRateService.swift: respuesta de `exchange-rate`. */
@Serializable
data class ConversionResult(val rate: Double, val convertedAmount: Double)

/**
 * Core/AIErrorMessage.swift: una entrada de la RPC `my_ai_quota()`, que
 * devuelve un objeto por funcion ({"ask-finances": {...}}).
 */
@Serializable
data class AIQuotaEntry(
    val used: Int,
    val limit: Int,
    val remaining: Int,
    /** "month" o "day". */
    val period: String,
) {
    /** Texto discreto para mostrar bajo el campo de pregunta. */
    val askCaption: String
        get() {
            val left = maxOf(remaining, 0)
            val whenText = if (period == "day") tr("hoy") else tr("este mes")
            return when (left) {
                0 -> tr("Ya no te quedan preguntas %@", whenText)
                1 -> tr("Te queda 1 pregunta %@", whenText)
                else -> tr("Te quedan %@ preguntas %@", left.toString(), whenText)
            }
        }
}

/** Features/DgiReceipts/DgiInvoiceLookup.swift: producto de la factura segun `lookup-dgi-receipt`. */
@Serializable
data class DgiLookupItem(
    val description: String,
    val quantity: Double? = null,
    val total: Double? = null,
    val category: String? = null,
)

@Serializable
data class DgiLookupBreakdownEntry(val category: String, val amount: Double)

/**
 * Cuerpo de `lookup-dgi-receipt` (este si usa snake_case). Todo menos
 * `status` es opcional: cada estado (confirmada / pendiente /
 * no_disponible / duplicada) trae un subconjunto distinto.
 */
@Serializable
data class DgiLookupResponse(
    val status: String,
    @SerialName("merchant_name") val merchantName: String? = null,
    val amount: Double? = null,
    @SerialName("authorized_at") val authorizedAt: String? = null,
    @SerialName("payment_methods") val paymentMethods: List<String>? = null,
    val items: List<DgiLookupItem>? = null,
    @SerialName("suggested_category") val suggestedCategory: String? = null,
    val breakdown: List<DgiLookupBreakdownEntry>? = null,
    @SerialName("income_total") val incomeTotal: Double? = null,
    @SerialName("backed_total") val backedTotal: Double? = null,
    @SerialName("income_backs_purchase") val incomeBacksPurchase: Boolean? = null,
    val mine: Boolean? = null,
    val message: String? = null,
)
