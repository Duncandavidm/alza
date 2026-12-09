package app.monavi.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.monavi.ui.theme.rememberReduceMotion
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.random.Random

/**
 * Celebración al canjear (Features/Rewards/MoneyRainView.swift): llueven billetes de MonAvi
 * mezclados con emojis de fiesta (3 de cada 5 son billetes). No recibe toques y se quita sola
 * con `onFinish` después de `durationSeconds`. Con Reducir movimiento no se dibuja.
 */
@Composable
fun MoneyRainView(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    pieceCount: Int = 46,
    durationSeconds: Double = 2.8,
    random: Random = Random.Default,
) {
    val reduceMotion = rememberReduceMotion()
    val finish by rememberUpdatedState(onFinish)
    val pieces = remember(pieceCount) { MoneyRain.makePieces(pieceCount, random) }
    val elapsed by rememberFrameTime(absolute = false, running = !reduceMotion)
    LaunchedEffect(Unit) {
        delay((durationSeconds * 1000).toLong())
        finish()
    }
    if (reduceMotion) return
    Canvas(modifier.fillMaxSize().clearAndSetSemantics { }) {
        val pt = 1.dp.toPx()
        for (piece in pieces) {
            val t = (elapsed - piece.delay) / piece.fall
            if (t < 0) continue
            val alpha = if (t > 0.85) maxOf(0.0, (1 - t) / 0.15) else 1.0
            if (alpha <= 0) continue
            val y = -40 * pt + (size.height + 80 * pt) * t
            val x = size.width * piece.x + piece.sway * pt * sin(elapsed * 3 + piece.x * 10)
            val center = Offset(x.toFloat(), y.toFloat())
            val angle = (360 * piece.spin * maxOf(0.0, elapsed - piece.delay)).toFloat()
            if (piece.emoji == null) {
                drawMonAviBill(center, piece.scale.toFloat(), angle, alpha.toFloat())
            } else {
                rotate(angle, center) {
                    drawCenteredText(piece.emoji, center, (30 * pt * piece.scale).toFloat(), alpha = alpha.toFloat())
                }
            }
        }
    }
}

object MoneyRain {
    /** Emojis de celebración que acompañan a los billetes. */
    val celebrationEmojis = listOf("🎉", "🥳", "🎊", "✨", "⭐", "🙌", "💚", "💸")

    /** 3 de cada 5 piezas son billetes de MonAvi. */
    fun isBill(index: Int): Boolean = index % 5 < 3

    class Piece(
        /** null = billete de MonAvi. */
        val emoji: String?,
        val x: Double,
        val delay: Double,
        val fall: Double,
        val spin: Double,
        val sway: Double,
        val scale: Double,
    )

    fun makePieces(count: Int, random: Random = Random.Default): List<Piece> = (0 until count).map { index ->
        Piece(
            emoji = if (isBill(index)) null else celebrationEmojis[index % celebrationEmojis.size],
            x = random.nextDouble(0.02, 0.98),
            delay = random.nextDouble(0.0, 0.9),
            fall = random.nextDouble(1.5, 2.3),
            spin = random.nextDouble(-0.9, 0.9),
            sway = random.nextDouble(10.0, 34.0),
            scale = random.nextDouble(0.75, 1.25),
        )
    }
}
