package app.monavi.features.summary

import android.graphics.CornerPathEffect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.monavi.core.summary.SummaryBucket
import app.monavi.core.summary.SummaryCategoryTotal
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import app.monavi.core.i18n.tr

// Las gráficas de SummaryView (Swift Charts) dibujadas con Canvas: barras con línea de promedio
// y eje Y a la derecha, y la torta (SectorMark con innerRadius 0.76, angularInset 2.5, radio 6).

/**
 * `Chart { BarMark ...; RuleMark(y: promedio) }` de 200 pt: barras por periodo, etiquetas del
 * eje X cada tanto (`SummaryLogic.axisLabels`), eje Y a la derecha con ~3 marcas y líneas guía,
 * y "Prom. X" sobre la línea punteada. Tocar/arrastrar elige una barra (`chartXSelection`).
 */
@Composable
fun SummaryBarChart(
    buckets: List<SummaryBucket>,
    average: Double,
    activeLabel: String?,
    onTouch: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val caption2 = MonAviTheme.type.caption2
    val axisStyle = caption2.copy(color = MonAviBrand.onDarkSurface.copy(alpha = 0.75f))
    val avgStyle = caption2.copy(color = MonAviBrand.onDarkSurface, fontWeight = FontWeight.Bold)
    val axisLabels = remember(buckets) { SummaryLogic.axisLabels(buckets).toSet() }
    val totals = buckets.map { it.total.toDouble() }
    val ticks = remember(totals, average) { SummaryLogic.yTicks(max(totals.maxOrNull() ?: 0.0, average)) }
    val cornerDp = if (buckets.size > 12) 3.dp else 8.dp

    Canvas(
        modifier
            .fillMaxWidth()
            .height(200.dp)
            .semantics { contentDescription = tr("Gráfica de barras del periodo") }
            .pointerInput(buckets) {
                fun labelAt(x: Float, plotWidth: Float): String? {
                    if (buckets.isEmpty() || x < 0 || x > plotWidth) return null
                    val slot = plotWidth / buckets.size
                    return buckets[(x / slot).toInt().coerceIn(0, buckets.size - 1)].label
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val plotWidth = size.width - yAxisWidthPx(ticks, measurer, axisStyle)
                    onTouch(labelAt(down.position.x, plotWidth))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        onTouch(labelAt(change.position.x, plotWidth))
                    }
                    onTouch(null)
                }
            },
    ) {
        val yAxisWidth = yAxisWidthPx(ticks, measurer, axisStyle)
        val plotWidth = size.width - yAxisWidth
        val xAxisHeight = 20.dp.toPx()
        val plotTop = 6.dp.toPx()
        val plotBottom = size.height - xAxisHeight
        val plotHeight = plotBottom - plotTop
        val top = ticks.last().takeIf { it > 0 } ?: 1.0
        fun y(value: Double): Float = plotBottom - (value / top * plotHeight).toFloat()

        // Líneas guía y etiquetas del eje Y (a la derecha).
        val gridColor = MonAviBrand.onDarkSurface.copy(alpha = 0.12f)
        ticks.forEach { tick ->
            val ty = y(tick)
            drawLine(gridColor, Offset(0f, ty), Offset(plotWidth, ty), strokeWidth = 0.5.dp.toPx())
            val layout = measurer.measure(SummaryLogic.compact(tick), axisStyle)
            drawText(layout, topLeft = Offset(plotWidth + 6.dp.toPx(), ty - layout.size.height / 2f))
        }

        // Barras.
        if (buckets.isNotEmpty()) {
            val slot = plotWidth / buckets.size
            val barWidth = max(slot * 0.62f, 1.5.dp.toPx())
            buckets.forEachIndexed { index, bucket ->
                val value = bucket.total.toDouble()
                val color = when {
                    activeLabel == null -> MonAviBrand.accentOnDark
                    bucket.label == activeLabel -> Color.White
                    else -> MonAviBrand.accentOnDark.copy(alpha = 0.35f)
                }
                val left = index * slot + (slot - barWidth) / 2f
                if (value > 0) {
                    val barTop = y(value)
                    val h = plotBottom - barTop
                    val r = min(cornerDp.toPx(), min(barWidth / 2f, h / 2f))
                    drawRoundRect(color, Offset(left, barTop), Size(barWidth, h), CornerRadius(r, r))
                }
                if (bucket.label in axisLabels) {
                    val layout = measurer.measure(bucket.label, axisStyle)
                    val cx = left + barWidth / 2f
                    drawText(layout, topLeft = Offset((cx - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width), plotBottom + 5.dp.toPx()))
                }
            }
        }

        // Promedio: línea punteada y "Prom. X" arriba a la derecha.
        if (average > 0) {
            val ay = y(average)
            drawLine(
                MonAviBrand.onDarkSurface.copy(alpha = 0.7f),
                Offset(0f, ay),
                Offset(plotWidth, ay),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
            val layout = measurer.measure(tr("Prom. %@", SummaryLogic.compact(average)), avgStyle)
            drawText(layout, topLeft = Offset(plotWidth - layout.size.width, ay - layout.size.height - 2.dp.toPx()))
        }
    }
}

private fun DrawScopeLessWidth(ticks: List<Double>, measure: (String) -> Int): Float =
    ticks.maxOfOrNull { measure(SummaryLogic.compact(it)) }?.toFloat() ?: 0f

private fun androidx.compose.ui.unit.Density.yAxisWidthPx(
    ticks: List<Double>,
    measurer: androidx.compose.ui.text.TextMeasurer,
    style: TextStyle,
): Float = DrawScopeLessWidth(ticks) { measurer.measure(it, style).size.width } + 6.dp.toPx()

/**
 * `Chart(categories) { SectorMark(angle:, innerRadius: .ratio(0.76), angularInset: 2.5)
 * .cornerRadius(6) }` de 270 pt: cada categoría con su color; las no elegidas al 22 %. Sin datos,
 * un anillo gris. Tocar una rebanada la elige; tocar el centro la quita.
 */
@Composable
fun SummaryDonutChart(
    categories: List<SummaryCategoryTotal>,
    selectedKey: String?,
    colorFor: (SummaryCategoryTotal) -> Color,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit,
) {
    Box(modifier.fillMaxWidth().height(270.dp), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(categories) {
                    detectTapGestures { position ->
                        val radius = min(size.width, size.height) / 2f
                        val dx = position.x - size.width / 2f
                        val dy = position.y - size.height / 2f
                        if (categories.isEmpty() || hypot(dx, dy) < radius * 0.76f) {
                            onSelect(null)
                            return@detectTapGestures
                        }
                        var angle = Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble()))
                        if (angle < 0) angle += 360.0
                        val total = categories.sumOf { it.total.toDouble() }
                        onSelect(SummaryLogic.categoryKey(categories, angle / 360.0 * total))
                    }
                },
        ) {
            val outer = min(size.width, size.height) / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            if (categories.isEmpty()) {
                val stroke = 22.dp.toPx()
                drawCircle(MonAviBrand.onDarkSurface.copy(alpha = 0.15f), radius = outer - stroke / 2f, center = c, style = Stroke(stroke))
                return@Canvas
            }
            val inner = outer * 0.76f
            val total = categories.sumOf { it.total.toDouble() }
            if (total <= 0) return@Canvas
            var start = 0.0
            categories.forEach { item ->
                val sweep = item.total.toDouble() / total * 360.0
                val alpha = if (selectedKey == null || selectedKey == item.key) 1f else 0.22f
                drawSector(c, outer, inner, start, sweep, 2.5.dp.toPx(), 6.dp.toPx(), colorFor(item).copy(alpha = alpha))
                start += sweep
            }
        }
        center()
    }
}

/** Rebanada de anillo con separación de ancho constante y esquinas redondeadas. */
private fun DrawScope.drawSector(
    c: Offset,
    outer: Float,
    inner: Float,
    startDeg: Double,
    sweepDeg: Double,
    insetPx: Float,
    cornerPx: Float,
    color: Color,
) {
    val outerInset = Math.toDegrees((insetPx / outer).toDouble())
    val innerInset = Math.toDegrees((insetPx / inner).toDouble())
    val full = sweepDeg >= 359.999
    val o0 = startDeg + if (full) 0.0 else outerInset
    val o1 = startDeg + sweepDeg - if (full) 0.0 else outerInset
    val i0 = startDeg + if (full) 0.0 else innerInset
    val i1 = startDeg + sweepDeg - if (full) 0.0 else innerInset
    if (o1 <= o0) return
    fun point(r: Float, deg: Double): Offset {
        val rad = Math.toRadians(deg - 90.0)
        return Offset(c.x + r * cos(rad).toFloat(), c.y + r * sin(rad).toFloat())
    }
    val path = android.graphics.Path()
    val outerSteps = max(2, ((o1 - o0) / 2.0).toInt())
    for (s in 0..outerSteps) {
        val p = point(outer, o0 + (o1 - o0) * s / outerSteps)
        if (s == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    if (i1 > i0) {
        val innerSteps = max(2, ((i1 - i0) / 2.0).toInt())
        for (s in 0..innerSteps) {
            val p = point(inner, i1 - (i1 - i0) * s / innerSteps)
            path.lineTo(p.x, p.y)
        }
    } else {
        val mid = point(inner, (startDeg + sweepDeg / 2.0))
        path.lineTo(mid.x, mid.y)
    }
    path.close()
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.FILL
        this.color = color.toArgb()
        pathEffect = CornerPathEffect(cornerPx)
    }
    drawIntoCanvas { it.nativeCanvas.drawPath(path, paint) }
}
