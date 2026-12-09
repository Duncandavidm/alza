package app.monavi.system.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.monavi.R
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.colorFromHex
import androidx.compose.ui.graphics.Color

// Port de MonAviWidget/BudgetWidget.swift: cuánto llevas gastado en cada presupuesto. Lee el
// snapshot que deja Presupuestos (o Hoy) al cargar; no habla con Supabase.

class BudgetWidget : GlanceAppWidget() {
    /** systemSmall (1 presupuesto) y systemMedium (hasta 4) de iOS; el alto real decide cuántos caben. */
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = WidgetSnapshotStore.from(context)
        provideContent {
            val revision = widgetRevision()
            val snapshot = remember(revision) { store.loadBudgets() }
            InAppLanguage { BudgetWidgetContent(snapshot) }
        }
    }

    companion object {
        /** Tamaños de referencia (2×2 y 4×2 de un teléfono típico). */
        val SMALL = DpSize(150.dp, 150.dp)
        val MEDIUM = DpSize(320.dp, 150.dp)

        /**
         * Cuántos presupuestos se muestran: 1 en el chico (como iOS); en el mediano, los que
         * quepan debajo del título (~32dp cada uno), hasta 4.
         */
        fun itemsToShow(size: DpSize): Int =
            if (size.width < 200.dp) 1 else ((size.height.value - 42f) / 32f).toInt().coerceIn(1, 4)

        /** `BudgetTimelineProvider.previewSnapshot` de iOS. */
        val preview = BudgetWidgetSnapshot(
            items = listOf(
                BudgetWidgetSnapshot.Item("Comida", "🍔", "#00A585", 180.0, 250.0, 0.72),
                BudgetWidgetSnapshot.Item("Transporte", "🚗", "#F4A07A", 95.0, 80.0, 1.19),
            ),
            updatedAt = 0,
        )
    }
}

class BudgetWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BudgetWidget()
}

@Composable
internal fun BudgetWidgetContent(snapshot: BudgetWidgetSnapshot?) {
    val context = LocalContext.current
    val items = snapshot?.items.orEmpty()
    Box(
        modifier = GlanceModifier.widgetContainer().padding(12.dp).clickable(openAppAction(context)),
        contentAlignment = if (items.isEmpty()) Alignment.Center else Alignment.TopStart,
    ) {
        if (items.isEmpty()) BudgetEmpty() else BudgetList(items.take(BudgetWidget.itemsToShow(LocalSize.current)))
    }
}

@Composable
private fun BudgetList(items: List<BudgetWidgetSnapshot.Item>) {
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_budget),
                contentDescription = null,
                colorFilter = ColorFilter.tint(WidgetColors.brand),
                modifier = GlanceModifier.size(14.dp),
            )
            Spacer(GlanceModifier.width(4.dp))
            Text(tr("Presupuestos"), style = WidgetType.style(WidgetType.caption, weight = FontWeight.Bold))
        }
        items.forEach { item ->
            Spacer(GlanceModifier.height(8.dp))
            BudgetRow(item)
        }
        Spacer(GlanceModifier.defaultWeight())
    }
}

@Composable
private fun BudgetRow(item: BudgetWidgetSnapshot.Item) {
    val barColor = if (item.isOver) WidgetColors.alert else ColorProvider(colorFromHex(item.colorHex) ?: Color.Gray)
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${item.emoji} ${WidgetFormat.budgetCategory(item.category)}",
                style = WidgetType.style(WidgetType.caption2, weight = FontWeight.Medium),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                item.percentText,
                style = WidgetType.style(
                    WidgetType.caption2,
                    if (item.isOver) WidgetColors.alert else WidgetColors.secondary,
                    FontWeight.Medium,
                ),
            )
        }
        Spacer(GlanceModifier.height(3.dp))
        // Android 12+ pinta la barra con el color del presupuesto; antes, con el de la marca.
        LinearProgressIndicator(
            progress = item.ratio.coerceIn(0.0, 1.0).toFloat(),
            color = barColor,
            backgroundColor = WidgetColors.track,
            modifier = GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(3.dp),
        )
    }
}

@Composable
private fun BudgetEmpty() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_budget),
            contentDescription = null,
            colorFilter = ColorFilter.tint(WidgetColors.secondary),
            modifier = GlanceModifier.size(20.dp),
        )
        Spacer(GlanceModifier.height(6.dp))
        Text(
            tr("Abre MonAvi y crea un presupuesto"),
            style = TextStyle(fontSize = WidgetType.caption2, color = WidgetColors.secondary, textAlign = TextAlign.Center),
        )
    }
}
