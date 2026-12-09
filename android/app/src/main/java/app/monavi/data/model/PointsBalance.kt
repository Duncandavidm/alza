package app.monavi.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Port del struct PointsBalance de MonAvi/Core/Supabase/CardPointsRepository.swift

/**
 * Saldos del usuario (vista `points_balances`). Dos monedas (0036):
 * cashback en centavos (`confirmed_points` canjeable, `pending_points` por
 * confirmar) y puntos por habitos (`habit_points` saldo,
 * `habit_points_earned` total historico, define el nivel). Columnas que
 * faltan o llegan en null -> 0.
 */
@Serializable
data class PointsBalance(
    @SerialName("user_id") val userId: String,
    /** Cashback disponible, en centavos. */
    @SerialName("confirmed_points") val confirmedPoints: Int = 0,
    /** Cashback por confirmar, en centavos. */
    @SerialName("pending_points") val pendingPoints: Int = 0,
    /** Puntos por habitos disponibles para canjear. */
    @SerialName("habit_points") val habitPoints: Int = 0,
    /** Puntos por habitos ganados en total (para el nivel). */
    @SerialName("habit_points_earned") val habitPointsEarned: Int = 0,
) {
    /** Saldo canjeable en la moneda de un comercio. */
    fun spendable(currency: RewardCurrency): Int = when (currency) {
        RewardCurrency.CASHBACK -> confirmedPoints
        RewardCurrency.PUNTOS -> habitPoints
    }

    companion object {
        fun zero(userId: String = java.util.UUID.randomUUID().toString()) = PointsBalance(userId = userId)
    }
}
