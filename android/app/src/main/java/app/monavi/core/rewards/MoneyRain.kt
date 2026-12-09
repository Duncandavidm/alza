package app.monavi.core.rewards

import kotlin.random.Random

/**
 * Parte pura de `MoneyRainView` (Features/Rewards/MoneyRainView.swift): la
 * mezcla de billetes y emojis de la lluvia al canjear. `random` se inyecta
 * (iOS usa el generador del sistema).
 */
object MoneyRain {
    data class Piece(
        val kind: Kind,
        /** 0...1 del ancho. */
        val x: Double,
        /** Segundos. */
        val delay: Double,
        /** Segundos que tarda en caer. */
        val fall: Double,
        /** Vueltas por segundo. */
        val spin: Double,
        /** Vaiven lateral (puntos). */
        val sway: Double,
        val scale: Double,
    ) {
        sealed class Kind {
            data object Bill : Kind()
            data class Emoji(val emoji: String) : Kind()
        }
    }

    /** Emojis de celebracion que acompañan a los billetes. */
    val celebrationEmojis = listOf("🎉", "🥳", "🎊", "✨", "⭐", "🙌", "💚", "💸")

    /** 3 de cada 5 piezas son billetes de MonAvi; el resto, emojis de fiesta. */
    fun isBill(index: Int): Boolean = index % 5 < 3

    fun makePieces(count: Int, random: Random = Random.Default): List<Piece> {
        val emojis = celebrationEmojis
        return (0 until count).map { index ->
            val kind = if (isBill(index)) Piece.Kind.Bill else Piece.Kind.Emoji(emojis[index % emojis.size])
            Piece(
                kind = kind,
                x = random.closed(0.02, 0.98),
                delay = random.closed(0.0, 0.9),
                fall = random.closed(1.5, 2.3),
                spin = random.closed(-0.9, 0.9),
                sway = random.closed(10.0, 34.0),
                scale = random.closed(0.75, 1.25),
            )
        }
    }

    /** `Double.random(in: a...b)` (rango cerrado). */
    private fun Random.closed(from: Double, to: Double): Double = from + (to - from) * nextDouble()
}
