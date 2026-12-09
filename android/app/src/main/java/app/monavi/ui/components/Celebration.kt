package app.monavi.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Lluvia de emojis de fiesta (Core/UI/Celebration.swift `EmojiParty`): primero un estallido
 * desde abajo y luego caen sin parar. Mismas partículas deterministas que iOS.
 */
@Composable
fun EmojiParty(modifier: Modifier = Modifier) {
    val time by rememberFrameTime(absolute = false)
    val particles = remember { EmojiPartyParticles() }
    Canvas(modifier.fillMaxSize().clearAndSetSemantics { }) {
        val t = time
        val pt = 1.dp.toPx()
        val w = size.width
        val h = size.height
        if (t < 3.2) {
            val gravity = 900.0 * pt
            for (p in particles.burst) {
                val x = w / 2 + cos(p.burstAngle) * p.burstSpeed * pt * t
                val y = h * 0.92 + sin(p.burstAngle) * p.burstSpeed * pt * t + 0.5 * gravity * t * t
                val center = Offset(x.toFloat(), y.toFloat())
                rotate(Math.toDegrees(p.spin * t).toFloat(), center) {
                    drawCenteredText(p.emoji, center, (p.size * pt).toFloat())
                }
            }
        }
        val fallHeight = h + 80 * pt
        for (p in particles.rain) {
            if (t <= p.delay * 0.4) continue
            val elapsed = t - p.delay * 0.4
            val y = (elapsed * p.speed * pt) % fallHeight - 40 * pt
            val x = p.x * w + sin(elapsed * p.sway) * 22 * pt
            val center = Offset(x.toFloat(), y.toFloat())
            rotate(Math.toDegrees(p.spin * elapsed).toFloat(), center) {
                drawCenteredText(p.emoji, center, (p.size * pt).toFloat())
            }
        }
    }
}

private class PartyParticle(
    val emoji: String,
    val x: Double,
    val delay: Double,
    val speed: Double,
    val size: Double,
    val sway: Double,
    val spin: Double,
    val burstAngle: Double,
    val burstSpeed: Double,
)

private class EmojiPartyParticles {
    private val emojis = listOf("🎉", "🎊", "💸", "🧾", "🎁", "⭐️", "💚", "🥳", "💰", "🛍️", "✨", "🏆")

    private fun random(i: Int, k: Int): Double {
        val value = sin(i * 12.9898 + k * 78.233) * 43758.5453
        return value - floor(value)
    }

    private fun particle(i: Int) = PartyParticle(
        emoji = emojis[(random(i, 1) * emojis.size).toInt() % emojis.size],
        x = random(i, 2),
        delay = random(i, 3) * 4,
        speed = 90 + random(i, 4) * 110,
        size = 22 + random(i, 5) * 18,
        sway = 0.6 + random(i, 6) * 1.6,
        spin = (random(i, 7) - 0.5) * 3,
        burstAngle = (-90 + (random(i, 8) - 0.5) * 110) * Math.PI / 180,
        burstSpeed = 480 + random(i, 9) * 420,
    )

    val burst = (0 until 28).map { particle(it) }
    val rain = (100 until 138).map { particle(it) }
}

/** Qué se celebra: título, mensaje y emoji grande (CelebrationEvent de iOS). */
@Immutable
data class CelebrationEvent(
    val emoji: String,
    val title: String,
    val message: String,
    val id: String = UUID.randomUUID().toString(),
)

/**
 * Pantalla de fiesta reutilizable (meta de ahorro, mes en presupuesto, misión de bienvenida):
 * degradado de marca, lluvia de emojis, sonido + vibración y el botón "¡Genial!".
 */
@Composable
fun CelebrationOverlay(
    event: CelebrationEvent,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    playFeedback: Boolean = true,
) {
    val feedback = rememberCelebrationFeedback()
    val appeared = remember(event.id) { Animatable(0f) }
    LaunchedEffect(event.id) {
        if (playFeedback) feedback.playCelebration()
        kotlinx.coroutines.delay(100)
        appeared.animateTo(1f, IosMotion.spring(response = 0.6f, dampingFraction = 0.6f))
    }
    val a = appeared.value
    Box(
        modifier
            .fillMaxSize()
            // Bloquea los toques a lo que está debajo, como el overlay de iOS.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.96f }.background(MonAviBrand.headerGradient))
        EmojiParty()
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(24.dp)
                .graphicsLayer { alpha = a.coerceIn(0f, 1f) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Spacer(Modifier.weight(1f))
            Text(
                event.emoji,
                fontSize = 88.sp,
                modifier = Modifier
                    .graphicsLayer {
                        val s = 0.2f + 0.8f * a
                        scaleX = s
                        scaleY = s
                        rotationZ = -30f * (1f - a)
                    }
                    .clearAndSetSemantics { },
            )
            Text(
                event.title,
                style = MonAviTheme.type.largeTitle.rounded().weight(FontWeight.ExtraBold),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                event.message,
                style = MonAviTheme.type.title3.weight(FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.9f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(MonAviShapes.capsule)
                    .background(Color.White)
                    .iosClickable(onClick = onDismiss)
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(tr("¡Genial!"), style = MonAviTheme.type.headline, color = MonAviBrand.primaryDark)
            }
        }
    }
}

/**
 * `.celebration($event)` de iOS: muestra la fiesta encima de `content` cuando `event` no es
 * null, con fade de 0.3 s.
 */
@Composable
fun CelebrationHost(
    event: CelebrationEvent?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Box(modifier) {
        content()
        AnimatedVisibility(
            visible = event != null,
            enter = fadeIn(IosMotion.easeInOut(0.3f)),
            exit = fadeOut(IosMotion.easeOut(0.3f)),
        ) {
            val last = remember { mutableLastEvent() }
            if (event != null) last.value = event
            last.value?.let { current ->
                CelebrationOverlay(event = current, onDismiss = { scope.launch { onDismiss() } })
            }
        }
    }
}

private fun mutableLastEvent() = androidx.compose.runtime.mutableStateOf<CelebrationEvent?>(null)
