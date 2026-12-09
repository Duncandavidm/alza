package app.monavi.ui.components

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.monavi.ui.theme.IosMotion

/**
 * `PressableButtonStyle` / `.pressable(scale:)` de iOS (Core/Microinteractions.swift):
 * se encoge un poco al presionar y vuelve con resorte (response 0.25, damping 0.6).
 * Solo observa el toque: se combina con cualquier `clickable`.
 */
fun Modifier.pressable(scale: Float = 0.96f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val current by animateFloatAsState(if (pressed) scale else 1f, IosMotion.press(), label = "pressable")
    this
        .graphicsLayer {
            scaleX = current
            scaleY = current
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressed = true
                waitForUpOrCancellation(pass = PointerEventPass.Initial)
                pressed = false
            }
        }
}

/**
 * Botón "plano" de iOS (`.buttonStyle(.plain)` / borderless): sin ripple de Material;
 * al presionar, el contenido se atenúa como en iPhone.
 */
fun Modifier.iosClickable(
    enabled: Boolean = true,
    pressedAlpha: Float = 0.55f,
    role: Role = Role.Button,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    this
        .graphicsLayer { alpha = if (pressed) pressedAlpha else 1f }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
            onClick = onClick,
        )
}

/**
 * `.shadow(color:, radius:, x:, y:)` de SwiftUI: sombra difuminada del contorno (no la
 * elevación de Material). Se dibuja detrás del contenido (API 28+; en 26-27 no se ve).
 */
fun Modifier.iosShadow(
    color: Color = Color.Black.copy(alpha = 0.33f),
    radius: Dp,
    x: Dp = 0.dp,
    y: Dp = 0.dp,
    shape: Shape = RectangleShape,
): Modifier = drawBehind {
    val blur = radius.toPx()
    val outline = shape.createOutline(size, layoutDirection, this)
    val paint = Paint().apply {
        this.color = color
        if (blur > 0f) asFrameworkPaint().maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
    }
    drawIntoCanvas { canvas ->
        canvas.save()
        canvas.translate(x.toPx(), y.toPx())
        canvas.drawOutline(outline, paint)
        canvas.restore()
    }
}

/**
 * `.strokeBorder(color, style: StrokeStyle(lineWidth:, dash:))` de iOS: borde (punteado o
 * continuo) dibujado hacia adentro de la forma.
 */
fun Modifier.strokeBorder(
    color: Color,
    width: Dp,
    shape: Shape,
    dash: List<Dp>? = null,
): Modifier = drawWithContent {
    drawContent()
    if (color.alpha == 0f) return@drawWithContent
    val w = width.toPx()
    val inset = w / 2f
    val inner = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
    if (inner.width <= 0f || inner.height <= 0f) return@drawWithContent
    val outline = shape.createOutline(inner, layoutDirection, this)
    val effect = dash?.let { d -> PathEffect.dashPathEffect(d.map { it.toPx() }.toFloatArray(), 0f) }
    translate(inset, inset) {
        drawOutline(outline, color, style = Stroke(width = w, pathEffect = effect))
    }
}

/** Contorno de una forma como Path (para recortes o trazos a mano). */
internal fun Outline.toPath(): Path = when (this) {
    is Outline.Generic -> path
    is Outline.Rectangle -> Path().apply { addRect(rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
}
