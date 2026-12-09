package app.monavi.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

// Port de MonAvi/Core/Models/SubscriptionRow.swift

/** Refleja public.subscriptions (solo la escribe la funcion que verifica la compra). */
@Serializable
data class SubscriptionRow(
    @SerialName("user_id") val userId: String,
    @SerialName("product_id") val productId: String,
    val status: String,
    @SerialName("apple_transaction_id") val appleTransactionId: String? = null,
    @SerialName("apple_original_transaction_id") val appleOriginalTransactionId: String? = null,
    @SerialName("expires_at") val expiresAt: Timestamp? = null,
)

/**
 * Fila de la RPC get_entitlement_status (la propia suscripcion). Sin filas
 * = no tiene ninguna. Otras columnas (ej. `via_family`) se ignoran.
 */
@Serializable
data class EntitlementRow(
    val status: String,
    @SerialName("product_id") val productId: String? = null,
    @SerialName("expires_at") val expiresAt: Timestamp? = null,
    /** En prueba gratis (0097): descuentos, bonos y canjes bloqueados. */
    @SerialName("is_trial") val isTrial: Boolean = false,
)

sealed class SubscriptionStatus {
    data object Unknown : SubscriptionStatus()
    data object None : SubscriptionStatus()
    data class Active(val expiresAt: Instant?) : SubscriptionStatus()
    data class InGracePeriod(val expiresAt: Instant?) : SubscriptionStatus()
    data object Expired : SubscriptionStatus()
    data object Revoked : SubscriptionStatus()

    val isEntitled: Boolean
        get() = when (this) {
            is Active, is InGracePeriod -> true
            Unknown, None, Expired, Revoked -> false
        }

    companion object {
        fun from(row: SubscriptionRow?): SubscriptionStatus = from(row?.status, row?.expiresAt)

        /** status == null equivale a "sin fila" (None). */
        fun from(status: String?, expiresAt: Instant?): SubscriptionStatus = when (status) {
            "active" -> Active(expiresAt)
            "in_grace_period" -> InGracePeriod(expiresAt)
            "expired" -> Expired
            "revoked" -> Revoked
            null -> None
            else -> Unknown
        }
    }
}
