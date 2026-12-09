package app.monavi.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import app.monavi.ui.theme.MonAviBrand
import android.graphics.Paint as NativePaint
import android.graphics.Typeface

/** Dibuja texto (emojis o "$") centrado en un punto con la API nativa (rápido en Canvas). */
internal fun DrawScope.drawCenteredText(
    text: String,
    center: Offset,
    sizePx: Float,
    color: Color = Color.Black,
    typeface: Typeface? = null,
    alpha: Float = 1f,
) {
    val paint = NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply {
        textSize = sizePx
        textAlign = NativePaint.Align.CENTER
        this.color = color.toArgb()
        this.alpha = (alpha.coerceIn(0f, 1f) * 255 * color.alpha).toInt()
        if (typeface != null) this.typeface = typeface
    }
    val metrics = paint.fontMetrics
    val baseline = center.y - (metrics.ascent + metrics.descent) / 2f
    drawContext.canvas.nativeCanvas.drawText(text, center.x, baseline, paint)
}

private val roundedHeavy: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

/**
 * Billete de dólar estilizado del fondo de carga (BrandLoadingView.swift `DollarBillView`),
 * centrado en `center`, de `widthPx` de ancho, girado `angle` grados.
 */
internal fun DrawScope.drawDollarBill(center: Offset, widthPx: Float, angle: Float, alpha: Float) {
    val lightGreen = Color(0xFF2E9B5F)
    val darkGreen = Color(0xFF1E7A48)
    val ink = Color(0xFFD9F2E3)
    val w = widthPx
    val h = w / 2.3f
    val pt = 1.dp.toPx()
    val inset = maxOf(2f * pt, w * 0.05f)
    val line = maxOf(0.75f * pt, w * 0.015f)
    val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
    rotate(angle, center) {
        drawRoundRect(
            brush = Brush.linearGradient(listOf(lightGreen, darkGreen), start = topLeft, end = topLeft + Offset(w, h)),
            topLeft = topLeft,
            size = Size(w, h),
            cornerRadius = CornerRadius(4f * pt),
            alpha = alpha,
        )
        drawRoundRect(
            color = ink.copy(alpha = 0.55f),
            topLeft = topLeft + Offset(inset + line / 2, inset + line / 2),
            size = Size(w - 2 * inset - line, h - 2 * inset - line),
            cornerRadius = CornerRadius(2.5f * pt),
            style = Stroke(line),
            alpha = alpha,
        )
        val ellW = w * 0.12f
        val ellH = h * 0.3f
        val side = inset + w * 0.06f
        drawOval(ink.copy(alpha = 0.35f), topLeft + Offset(side, (h - ellH) / 2f), Size(ellW, ellH), alpha = alpha)
        drawOval(ink.copy(alpha = 0.35f), topLeft + Offset(w - side - ellW, (h - ellH) / 2f), Size(ellW, ellH), alpha = alpha)
        val circle = h * 0.62f
        drawCircle(darkGreen, circle / 2f, center, alpha = alpha)
        drawCircle(ink.copy(alpha = 0.7f), circle / 2f - line / 2f, center, style = Stroke(line), alpha = alpha)
        drawCenteredText("$", center, h * 0.42f, ink, roundedHeavy, alpha)
    }
}

/** Billete verde de MonAvi (MoneyRainView.swift `MonAviBill`): 46x24 pt, centrado en `center`. */
internal fun DrawScope.drawMonAviBill(center: Offset, scale: Float, angle: Float, alpha: Float) {
    val pt = 1.dp.toPx()
    val w = 46f * pt
    val h = 24f * pt
    withTransform({
        rotate(angle, center)
        scale(scale, scale, center)
    }) {
        val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
        // sombra: black 0.15, radio 2, y 1
        drawRoundRect(Color.Black.copy(alpha = 0.10f), topLeft + Offset(0f, 1f * pt), Size(w, h), CornerRadius(5f * pt), alpha = alpha)
        drawRoundRect(
            Brush.linearGradient(listOf(MonAviBrand.primary, MonAviBrand.primaryDark), topLeft, topLeft + Offset(w, h)),
            topLeft, Size(w, h), CornerRadius(5f * pt), alpha = alpha,
        )
        drawRoundRect(
            Color.White.copy(alpha = 0.45f), topLeft + Offset(3f * pt, 3f * pt), Size(w - 6f * pt, h - 6f * pt),
            CornerRadius(3f * pt), style = Stroke(1f * pt), alpha = alpha,
        )
        drawCircle(Color.White.copy(alpha = 0.8f), 7.5f * pt, center, style = Stroke(1.4f * pt), alpha = alpha)
        drawCenteredText("$", center, 10f * pt, Color.White, roundedHeavy, alpha)
    }
}

/** El billete de MonAvi como composable (46x24 dp). */
@Composable
fun MonAviBill(modifier: Modifier = Modifier) {
    Canvas(modifier.size(46.dp, 24.dp)) {
        drawMonAviBill(Offset(size.width / 2f, size.height / 2f), 1f, 0f, 1f)
    }
}
