package app.monavi.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.R
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rememberReduceMotion
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.tracking
import app.monavi.ui.theme.weight
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pantalla de carga de marca (Core/UI/BrandLoadingView.swift): el mark blanco al centro con
 * un anillo que "respira", el mensaje en mayúsculas debajo y billetes verdes cayendo sobre
 * el degradado oscuro. Se usa en vez de un spinner suelto en todos los estados de arranque.
 *
 * La primera vez en el proceso arranca en `darkSurface` (el color del splash) y el
 * degradado entra con un fade de 0.7 s; las siguientes ya aparece puesto.
 */
@Composable
fun BrandLoadingView(
    modifier: Modifier = Modifier,
    message: String = tr("Con sabiduría"),
    animated: Boolean = !rememberReduceMotion(),
) {
    val gradient = remember { Animatable(if (BrandLoadingLaunchState.hasAppearedOnce) 1f else 0f) }
    LaunchedEffect(Unit) {
        BrandLoadingLaunchState.hasAppearedOnce = true
        if (gradient.value < 1f) gradient.animateTo(1f, IosMotion.easeOut(0.7f))
    }

    val transition = rememberInfiniteTransition(label = "brandPulse")
    val pulseValue by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = IosMotion.easeInOutCurve), RepeatMode.Reverse),
        label = "pulse",
    )
    val pulse = if (animated) pulseValue else 0f
    val scale = 0.92f + (1.06f - 0.92f) * pulse

    Box(
        modifier
            .fillMaxSize()
            .background(MonAviBrand.darkSurface)
            .clearAndSetSemantics { contentDescription = message },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = gradient.value }
                .background(MonAviBrand.headerGradient),
        )
        FallingBillsLayer(animated = animated, modifier = Modifier.fillMaxSize())

        Box(
            Modifier
                .size(150.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .background(MonAviBrand.accentOnDark.copy(alpha = 0.08f), CircleShape),
        )
        Box(
            Modifier
                .size(170.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = 0.9f + (0.35f - 0.9f) * pulse
                }
                .border(2.dp, MonAviBrand.accentOnDark.copy(alpha = 0.55f), CircleShape),
        )
        Image(
            painterResource(R.drawable.monavi_mark_white),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(84.dp),
        )
        Text(
            message.uppercase(Locale.forLanguageTag("es")),
            style = MonAviTheme.type.caption.rounded().weight(FontWeight.Bold).tracking(3.sp),
            color = MonAviBrand.onDarkSurface.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .offset(y = (85 + 36).dp),
        )
    }
}

/** Si ya se mostró una BrandLoadingView en este proceso. */
internal object BrandLoadingLaunchState {
    var hasAppearedOnce = false
}

/** Parámetros fijos (pseudoaleatorios pero deterministas) de cada billete, igual que iOS. */
private class FallingBillSpec(
    val x: Float,
    val width: Float,
    val duration: Double,
    val phase: Double,
    val swaySpeed: Double,
    val swayPhase: Double,
    val rotationAmplitude: Double,
    val rotationSpeed: Double,
    val rotationPhase: Double,
    val opacity: Double,
) {
    companion object {
        val all: List<FallingBillSpec> by lazy {
            // Mismo LCG y misma semilla ("MonAvi") que iOS: mismos billetes en ambas apps.
            var seed = 0x4D6F6E417669L
            fun next(): Double {
                seed = seed * 6364136223846793005L + 1442695040888963407L
                return ((seed ushr 33) and 0xFFFFFF).toDouble() / 0xFFFFFF.toDouble()
            }
            fun range(lo: Double, hi: Double) = lo + (hi - lo) * next()
            val count = 14
            (0 until count).map { index ->
                val column = (index + range(0.15, 0.85)) / count
                FallingBillSpec(
                    x = column.toFloat(),
                    width = range(44.0, 90.0).toFloat(),
                    duration = range(6.0, 11.0),
                    phase = next(),
                    swaySpeed = range(0.6, 1.3),
                    swayPhase = range(0.0, PI * 2),
                    rotationAmplitude = range(10.0, 25.0),
                    rotationSpeed = range(0.3, 0.8),
                    rotationPhase = range(0.0, PI * 2),
                    opacity = range(0.18, 0.45),
                )
            }
        }
    }
}

@Composable
private fun FallingBillsLayer(animated: Boolean, modifier: Modifier = Modifier) {
    val time by rememberFrameTime(absolute = true, running = animated)
    Canvas(modifier) {
        val t = if (animated) time else 0.0
        val pt = 1.dp.toPx()
        for (spec in FallingBillSpec.all) {
            val width = spec.width * pt
            val height = width / 2.3f
            val progress = ((t / spec.duration + spec.phase) % 1.0).toFloat()
            val travel = size.height + height * 2
            val y = -height + progress * travel
            val sway = (sin(t * spec.swaySpeed + spec.swayPhase) * 12).toFloat() * pt
            val x = spec.x * size.width + sway
            val angle = (sin(t * spec.rotationSpeed + spec.rotationPhase) * spec.rotationAmplitude).toFloat()
            drawDollarBill(Offset(x, y), width, angle, spec.opacity.toFloat())
        }
    }
}
