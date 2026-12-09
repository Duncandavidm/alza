package app.monavi.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * `RoundedRectangle(cornerRadius:, style: .continuous)` de iOS: esquinas "squircle" (la curva
 * entra suave al lado recto en vez de un cuarto de círculo). Se usa el mismo algoritmo que
 * Figma ("corner smoothing" 0.6 ≈ iOS). Con `smoothing = 0` es un RoundedCornerShape normal.
 */
class ContinuousRoundedShape(
    private val radius: Dp,
    private val smoothing: Float = 0.6f,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }
        if (r <= 0f || size.minDimension <= 0f) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        return Outline.Generic(continuousRoundedPath(size, r, smoothing))
    }

    override fun equals(other: Any?): Boolean =
        other is ContinuousRoundedShape && other.radius == radius && other.smoothing == smoothing

    override fun hashCode(): Int = 31 * radius.hashCode() + smoothing.hashCode()
}

private data class CornerParams(
    val a: Float, val b: Float, val c: Float, val d: Float, val p: Float,
    val arcSection: Float, val radius: Float, val arcMeasure: Float,
)

private fun rad(deg: Float) = Math.toRadians(deg.toDouble())

private fun cornerParams(radiusIn: Float, smoothingIn: Float, budget: Float): CornerParams {
    val radius = min(radiusIn, budget)
    var smoothing = smoothingIn
    var p = (1 + smoothing) * radius
    if (p > budget) {
        // Como iOS: si no cabe todo el suavizado, se reduce (las cápsulas quedan redondas).
        val maxSmoothing = budget / radius - 1f
        smoothing = min(smoothing, maxOf(0f, maxSmoothing))
        p = min(p, budget)
    }
    val arcMeasure = 90f * (1f - smoothing)
    val arcSection = (sin(rad(arcMeasure / 2.0f)) * radius * sqrt(2.0)).toFloat()
    val angleAlpha = (90f - arcMeasure) / 2f
    val p3ToP4 = (radius * tan(rad(angleAlpha / 2f))).toFloat()
    val angleBeta = 45f * smoothing
    val c = (p3ToP4 * cos(rad(angleBeta))).toFloat()
    val d = (c * tan(rad(angleBeta))).toFloat()
    val b = (p - arcSection - c - d) / 3f
    val a = 2f * b
    return CornerParams(a, b, c, d, p, arcSection, radius, arcMeasure)
}

fun continuousRoundedPath(size: Size, cornerRadius: Float, smoothing: Float = 0.6f): Path {
    val w = size.width
    val h = size.height
    val k = cornerParams(cornerRadius, smoothing, min(w, h) / 2f)
    val (a, b, c, d, p, _, r, arcMeasure) = k
    val path = Path()
    fun arc(cx: Float, cy: Float, centerAngle: Float) {
        path.arcTo(
            rect = Rect(cx - r, cy - r, cx + r, cy + r),
            startAngleDegrees = centerAngle - arcMeasure / 2f,
            sweepAngleDegrees = arcMeasure,
            forceMoveTo = false,
        )
    }
    // Arriba-derecha
    path.moveTo(w - p, 0f)
    path.relativeCubicTo(a, 0f, a + b, 0f, a + b + c, d)
    arc(w - r, r, -45f)
    path.relativeCubicTo(d, c, d, b + c, d, a + b + c)
    // Abajo-derecha
    path.lineTo(w, h - p)
    path.relativeCubicTo(0f, a, 0f, a + b, -d, a + b + c)
    arc(w - r, h - r, 45f)
    path.relativeCubicTo(-c, d, -(b + c), d, -(a + b + c), d)
    // Abajo-izquierda
    path.lineTo(p, h)
    path.relativeCubicTo(-a, 0f, -(a + b), 0f, -(a + b + c), -d)
    arc(r, h - r, 135f)
    path.relativeCubicTo(-d, -c, -d, -(b + c), -d, -(a + b + c))
    // Arriba-izquierda
    path.lineTo(0f, p)
    path.relativeCubicTo(0f, -a, 0f, -(a + b), d, -(a + b + c))
    arc(r, r, 225f)
    path.relativeCubicTo(c, -d, b + c, -d, a + b + c, -d)
    path.close()
    return path
}

/** Radios de esquina que usa iOS en toda la app (los más comunes primero). */
object MonAviRadius {
    val xs = 4.dp        // billetes, detalles chicos
    val sm = 10.dp       // impresora del recibo, chips cuadrados
    val md = 12.dp       // teclas del teclado, chips de presupuesto, campos del onboarding
    val card = 14.dp     // tarjetas de aviso en Hoy, campo de contraseña (el más usado)
    val lg = 16.dp       // tarjetas de lista, banners
    val xl = 18.dp       // cupones y regalos
    val xxl = 20.dp      // tarjetas de Resumen, saldos, overlay del carrito
    val hero = 24.dp
    val sheet = 26.dp    // tarjeta del recibo
    val heroCard = 28.dp // tarjeta grande con degradado (Resumen)
}

/** Formas listas (continuas, como iOS). */
object MonAviShapes {
    val xs = ContinuousRoundedShape(MonAviRadius.xs)
    val sm = ContinuousRoundedShape(MonAviRadius.sm)
    val md = ContinuousRoundedShape(MonAviRadius.md)
    val card = ContinuousRoundedShape(MonAviRadius.card)
    val lg = ContinuousRoundedShape(MonAviRadius.lg)
    val xl = ContinuousRoundedShape(MonAviRadius.xl)
    val xxl = ContinuousRoundedShape(MonAviRadius.xxl)
    val hero = ContinuousRoundedShape(MonAviRadius.hero)
    val sheet = ContinuousRoundedShape(MonAviRadius.sheet)
    val heroCard = ContinuousRoundedShape(MonAviRadius.heroCard)

    /** `Capsule()` de iOS. */
    val capsule = RoundedCornerShape(percent = 50)
}

internal val materialShapes = Shapes(
    extraSmall = RoundedCornerShape(MonAviRadius.sm),
    small = RoundedCornerShape(MonAviRadius.md),
    medium = RoundedCornerShape(MonAviRadius.card),
    large = RoundedCornerShape(MonAviRadius.xxl),
    extraLarge = RoundedCornerShape(MonAviRadius.heroCard),
)
