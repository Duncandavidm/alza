package app.monavi.features.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.monavi.core.CategoryDisplay
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.features.onboarding.FormSection
import app.monavi.features.settings.ErrorAlert
import app.monavi.features.settings.SegmentedControl
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import java.math.BigDecimal
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Port de MonAvi/Features/Insights/SpendingInsightsView.swift (Swift Charts → Canvas).

/** Entrada pública: "Gastos por categoría" (Análisis, Día). */
@Composable
fun SpendingInsightsEntry(onBack: () -> Unit) {
    SpendingInsightsScreen(onBack)
}

@Composable
fun SpendingInsightsScreen(onBack: (() -> Unit)?, viewModel: SpendingInsightsViewModel = viewModel()) {
    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        viewModel.refresh(userId)
    }
    SpendingInsightsContent(
        period = viewModel.period,
        onPeriodChange = viewModel::selectPeriod,
        spends = viewModel.categorySpends,
        isLoading = viewModel.isLoading,
        onBack = onBack,
    )
    ErrorAlert(viewModel.errorMessage, onDismiss = { viewModel.errorMessage = null })
}

/** SpendingInsightsView sin estado (también la usan las capturas). */
@Composable
fun SpendingInsightsContent(
    period: SpendingPeriod,
    onPeriodChange: (SpendingPeriod) -> Unit,
    spends: List<CategorySpend>,
    isLoading: Boolean,
    onBack: (() -> Unit)?,
) {
    val total = spends.fold(BigDecimal.ZERO) { acc, c -> acc + c.total }
    SettingsPage(title = tr("Gastos por categoría"), onBack = onBack) {
        FormSection {
            row {
                SegmentedControl(options = SpendingPeriod.entries.toList(), selected = period, label = { it.displayName }, onSelect = onPeriodChange)
            }
        }
        if (spends.isEmpty() && !isLoading) {
            ContentUnavailable(
                tr("Sin gastos en este periodo"),
                Icons.Outlined.PieChart,
                tr("Cuando registres gastos, aquí verás en qué se te va el dinero."),
            )
        } else {
            FormSection(header = tr("Total gastado: %@", money(total))) {
                row { DonutChart(spends) }
            }
            FormSection(header = tr("Top 3 categorías")) {
                spends.sortedByDescending { it.total }.take(3).forEach { item -> row { CategoryRow(item, total) } }
            }
            FormSection(header = tr("Todas las categorías")) {
                spends.forEach { item -> row { CategoryRow(item, total) } }
            }
        }
    }
}

/** Paleta por defecto de Swift Charts para `.foregroundStyle(by:)`. */
@Composable
private fun chartPalette(): List<Color> {
    val c = MonAviTheme.colors
    return listOf(c.systemBlue, c.systemGreen, c.systemOrange, c.systemPurple, c.systemRed, c.systemTeal, c.systemYellow, c.systemPink, c.systemIndigo, c.systemMint, c.systemGray)
}

/** `SectorMark(innerRadius: .ratio(0.6), angularInset: 1.5).cornerRadius(4)` + leyenda abajo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DonutChart(spends: List<CategorySpend>) {
    val palette = chartPalette()
    val values = spends.map { it.total.toDouble() }
    val sum = values.sum()
    Column(Modifier.fillMaxWidth().height(220.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            if (sum <= 0) return@Canvas
            val radius = min(size.width, size.height) / 2f
            val inner = radius * 0.6f
            val center = Offset(size.width / 2f, size.height / 2f)
            val insetDeg = if (values.size > 1) 1.5f else 0f
            var start = -90f
            values.forEachIndexed { index, value ->
                val sweep = (value / sum * 360.0).toFloat()
                val s = start + insetDeg / 2f
                val e = start + sweep - insetDeg / 2f
                if (e > s) drawPath(sectorPath(center, radius, inner, s, e), palette[index % palette.size])
                start += sweep
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            spends.forEachIndexed { index, item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(palette[index % palette.size]))
                    Spacer(Modifier.width(4.dp))
                    Text(item.category, style = MonAviTheme.type.caption2, color = MonAviTheme.colors.secondaryLabel)
                }
            }
        }
    }
}

private fun sectorPath(center: Offset, outer: Float, inner: Float, startDeg: Float, endDeg: Float): Path {
    fun point(r: Float, deg: Float): Offset {
        val rad = deg * PI.toFloat() / 180f
        return Offset(center.x + r * cos(rad), center.y + r * sin(rad))
    }
    return Path().apply {
        fillType = PathFillType.NonZero
        val outerRect = androidx.compose.ui.geometry.Rect(center - Offset(outer, outer), Size(outer * 2, outer * 2))
        val innerRect = androidx.compose.ui.geometry.Rect(center - Offset(inner, inner), Size(inner * 2, inner * 2))
        moveTo(point(outer, startDeg).x, point(outer, startDeg).y)
        arcTo(outerRect, startDeg, endDeg - startDeg, false)
        lineTo(point(inner, endDeg).x, point(inner, endDeg).y)
        arcTo(innerRect, endDeg, startDeg - endDeg, false)
        close()
    }
}

@Composable
private fun CategoryRow(item: CategorySpend, total: BigDecimal) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(CategoryDisplay.label(item.category), style = type.subheadline.weight(FontWeight.Medium), color = colors.label)
            if (total.signum() > 0) {
                val percent = item.total.multiply(BigDecimal(100)).divide(total, 10, java.math.RoundingMode.HALF_EVEN)
                Text(tr("%@%% del total", SpendingInsightsMath.wholeNumber(percent)), style = type.caption, color = colors.secondaryLabel)
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(money(item.total), style = type.subheadline.weight(FontWeight.SemiBold), color = colors.label)
            item.deltaPercent?.let { delta ->
                Text(SpendingInsightsMath.deltaText(delta), style = type.caption2, color = if (delta.signum() >= 0) colors.systemRed else colors.systemGreen)
            }
        }
    }
}
