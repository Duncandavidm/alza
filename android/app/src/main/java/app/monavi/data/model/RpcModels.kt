package app.monavi.data.model

import app.monavi.core.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId

// Respuestas de RPC que en iOS viven junto a su pantalla o servicio.

/** Core/IncomeVerification.swift: RPC `my_income_status` (0100). */
@Serializable
data class IncomeStatus(
    val cap: Money,
    @SerialName("verified_income") val verifiedIncome: Money? = null,
    @SerialName("verified_until") val verifiedUntil: String? = null,
    @SerialName("income_30d") val income30d: Money,
    @SerialName("request_status") val requestStatus: String? = null,
    @SerialName("request_note") val requestNote: String? = null,
    @SerialName("in_review") val inReview: Boolean,
) {
    /** Verificado y vigente: `verified_until` (dia UTC) >= hoy (inicio del dia local). */
    fun isVerified(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (verifiedIncome == null) return false
        val until = InvoiceDateFormat.date(verifiedUntil) ?: return false
        return !until.isBefore(now.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant())
    }

    val hasPendingRequest: Boolean get() = requestStatus == "pendiente"

    /** Sus ingresos del ultimo mes pasan del tope y no los ha verificado. */
    fun shouldOfferVerification(now: Instant = Instant.now()): Boolean =
        income30d > cap && !isVerified(now) && !hasPendingRequest
}

/** Core/IncomeVerification.swift: tipo de documento que se sube. */
enum class IncomeDocumentKind(val raw: String) {
    TALONARIO("talonario"),
    CARTA_TRABAJO("carta_trabajo"),
    CSS("css"),
    ESTADO_CUENTA("estado_cuenta"),
    DECLARACION_RENTA("declaracion_renta"),
    OTRO("otro");

    val id: String get() = raw

    val title: String
        get() = when (this) {
            TALONARIO -> tr("Talonario o comprobante de pago")
            CARTA_TRABAJO -> tr("Carta de trabajo")
            CSS -> tr("Constancia de la CSS")
            ESTADO_CUENTA -> tr("Estado de cuenta (últimos 2 meses)")
            DECLARACION_RENTA -> tr("Declaración de renta")
            OTRO -> tr("Otro documento")
        }
}

/** Features/Dashboard/WelcomeMissionCard.swift: RPC `welcome_mission_status` (0104). */
@Serializable
data class WelcomeMissionStatus(
    val enabled: Boolean,
    val expenses: Int,
    val invoice: Boolean,
    val budget: Boolean,
    val claimed: Boolean,
    val reward: String? = null,
    @SerialName("cashback_cents") val cashbackCents: Int,
) {
    val doneCount: Int get() = (if (expenses >= 3) 1 else 0) + (if (invoice) 1 else 0) + (if (budget) 1 else 0)
    val isComplete: Boolean get() = doneCount == 3
    val isVisible: Boolean get() = enabled && !claimed
}

/** RPC `claim_welcome_mission`: el servidor entrega el premio una sola vez. */
@Serializable
data class WelcomeMissionClaimResult(
    val ok: Boolean,
    val error: String? = null,
    val kind: String? = null,
    val reward: String? = null,
    val merchant: String? = null,
    @SerialName("cashback_cents") val cashbackCents: Int? = null,
)

/** Features/DgiReceipts/InvoiceMonthSummaryView.swift: RPC `my_invoice_month_summary`. */
@Serializable
data class InvoiceMonthSummary(
    val month: String = "",
    val receipts: Int = 0,
    val spent: Double = 0.0,
    @SerialName("cashback_cents") val cashbackCents: Int = 0,
    @SerialName("merchant_count") val merchantCount: Int = 0,
    val merchants: List<MerchantLine> = emptyList(),
) {
    @Serializable
    data class MerchantLine(val name: String, val receipts: Int, val amount: Double) {
        val id: String get() = name
    }
}

/**
 * Features/DgiReceipts/PurchasesView.swift: renglon de factura de la RPC
 * `my_purchases` (0083). Campos faltantes o raros -> "" / null.
 */
@Serializable
data class Purchase(
    val description: String = "",
    val merchant: String = "",
    @Serializable(with = LenientDoubleSerializer::class) val quantity: Double? = null,
    @SerialName("unit_price") @Serializable(with = LenientDoubleSerializer::class) val unitPrice: Double? = null,
    @Serializable(with = LenientDoubleSerializer::class) val total: Double? = null,
    @SerialName("bought_at") @Serializable(with = LenientInstantSerializer::class) val boughtAt: Instant? = null,
)

/** Features/Rewards/HabitCouponsView.swift: como va la persona en el mes (RPC `my_habit_coupons`). */
@Serializable
data class FinancialMonth(
    val month: String,
    val income: Double,
    val expenses: Double,
    @SerialName("savings_rate") val savingsRate: Double? = null,
    @SerialName("logged_days") val loggedDays: Int,
    val budgets: Int,
    @SerialName("budgets_met") val budgetsMet: Int,
    val receipts: Int,
    @SerialName("overdue_bills") val overdueBills: Int,
    val score: Double,
)

/** Un cupon que se gana con buenos habitos (lo crea MonAvi en el panel). */
@Serializable
data class HabitCouponRule(
    val id: String,
    val name: String,
    val reason: String,
    @SerialName("rule_type") val ruleType: String,
    val threshold: Double,
    @SerialName("min_logged_days") val minLoggedDays: Int,
    val coupon: String,
    val merchant: String,
    @SerialName("merchant_logo_url") val merchantLogoUrl: String? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
    @SerialName("earned_count") val earnedCount: Int,
)

/** Respuesta de `my_habit_coupons` (tolerante: lo que no se entienda queda vacio). */
data class HabitCouponsResponse(val thisMonth: FinancialMonth?, val rules: List<HabitCouponRule>) {
    companion object {
        val EMPTY = HabitCouponsResponse(thisMonth = null, rules = emptyList())
    }
}

/** Fila de `card_transactions` para la etiqueta "+X puntos" en Hoy. */
@Serializable
data class CardTransactionPoints(
    @SerialName("transaction_id") val transactionId: String? = null,
    @SerialName("points_awarded") val pointsAwarded: Int? = null,
)

/** Estado actual de un canje (para saber cuando el cajero lo valido). */
@Serializable
data class RedemptionStatusRow(
    val status: RewardRedemptionStatus,
    @SerialName("delivered_at") val deliveredAt: Timestamp? = null,
)
