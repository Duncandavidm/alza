package app.monavi.data.model

import app.monavi.core.Cashback
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Port de los tipos de MonAvi/Core/Supabase/ReferralRepository.swift

/**
 * Resumen de "Invita amigos" (RPC `my_referral_summary`). Contadores en
 * null -> 0.
 */
@Serializable
data class ReferralSummary(
    val code: String = "",
    /** Personas que se unieron con tu codigo. */
    val invited: Int = 0,
    /** Invitaciones que ya dieron puntos. */
    val rewarded: Int = 0,
    /** Invitaciones que todavia esperan la primera factura. */
    val pending: Int = 0,
    /** Puntos ganados por invitar. */
    @SerialName("points_earned") val pointsEarned: Int = 0,
    /** true si todavia puede usar el codigo de un amigo (7 dias, sin haber usado uno). */
    @SerialName("can_apply_code") val canApplyCode: Boolean = false,
    /** El codigo que uso, si uso uno. */
    @SerialName("applied_code") val appliedCode: String? = null,
) {
    companion object {
        val EMPTY = ReferralSummary()
    }
}

/** Cashback de una invitacion, en centavos: `referrer` (quien invita) y `referee` (invitado). */
@Serializable
data class ReferralRewardCents(val referrer: Int, val referee: Int) {
    val referrerText: String get() = Cashback.format(referrer)
    val refereeText: String get() = Cashback.format(referee)

    companion object {
        val DEFAULT = ReferralRewardCents(referrer = 100, referee = 50)
    }
}
