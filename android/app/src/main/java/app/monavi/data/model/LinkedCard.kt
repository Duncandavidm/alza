package app.monavi.data.model

import app.monavi.core.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Port de MonAvi/Core/Models/LinkedCard.swift

@Serializable
enum class CardBrand(val raw: String) {
    @SerialName("visa") VISA("visa"),
    @SerialName("mastercard") MASTERCARD("mastercard"),
    @SerialName("amex") AMEX("amex"),
    @SerialName("other") OTHER("other");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            VISA -> "Visa"
            MASTERCARD -> "Mastercard"
            AMEX -> "American Express"
            OTHER -> tr("Otra")
        }
}

@Serializable
enum class LinkedCardStatus(val raw: String) {
    @SerialName("active") ACTIVE("active"),
    @SerialName("paused") PAUSED("paused"),
    @SerialName("removed") REMOVED("removed");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            ACTIVE -> tr("Activa")
            PAUSED -> tr("Pausada")
            REMOVED -> tr("Eliminada")
        }
}

/**
 * Tarjeta vinculada para ganar puntos en comercios aliados. Guarda SOLO
 * marca + ultimos 4 + alias: nunca numero completo, CVV ni vencimiento.
 */
@Serializable
data class LinkedCard(
    val id: String,
    @SerialName("user_id") val userId: String,
    val brand: CardBrand,
    val last4: String,
    val alias: String,
    val status: LinkedCardStatus,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("consent_at") val consentAt: Timestamp,
    @SerialName("created_at") val createdAt: Timestamp,
    @SerialName("updated_at") val updatedAt: Timestamp,
)

@Serializable
data class NewLinkedCard(
    @SerialName("user_id") val userId: String,
    val brand: CardBrand,
    val last4: String,
    val alias: String,
    @SerialName("account_id") val accountId: String?,
)

/** Lo unico que se cambia despues de vincular: el estado (pausar/eliminar). */
@Serializable
data class LinkedCardStatusUpdate(val status: LinkedCardStatus)
