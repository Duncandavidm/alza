package app.monavi.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Port de los tipos de MonAvi/Core/Supabase/ConsentRepository.swift

/**
 * Consentimientos (Ley 81 de 2019 de Panama). `user_consents` es de solo
 * insercion; la vista `current_consents` da la ultima decision por proposito.
 */
enum class ConsentPurpose(val raw: String) {
    ESTUDIO_MERCADO("estudio_mercado"),
    PROGRAMA_RECOMPENSAS("programa_recompensas"),
    /** Push de promociones + bonos y regalos personalizados (0040). */
    OFERTAS("ofertas"),
    /** Enviar datos a la IA de terceros (0055). */
    IA("ia"),
}

@Serializable
data class ConsentDecision(
    val purpose: String,
    val granted: Boolean,
    @SerialName("text_version") val textVersion: Int? = null,
    @SerialName("decided_at") val decidedAt: Timestamp? = null,
)

@Serializable
data class NewConsent(
    @SerialName("user_id") val userId: String,
    val purpose: String,
    val granted: Boolean,
    @SerialName("text_version") val textVersion: Int,
    val source: String,
)
