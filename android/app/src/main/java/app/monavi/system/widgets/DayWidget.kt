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
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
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
import java.time.Instant

// Port de MonAviWidget/DayWidget.swift: "Tu día". Gastado hoy y en el mes, lo que te queda, los
// últimos movimientos y los botones Voz / Agregar. Lee el snapshot que deja la app
// (MonAviWidgets); no habla con Supabase.

/** Lo que dibuja el widget (también para la vista previa y las pruebas). */
data class DayWidgetState(val snapshot: DayWidgetSnapshot?, val hideAmounts: Boolean, val now: Instant)

class DayWidget : GlanceAppWidget() {
    /** systemSmall / systemMedium / systemLarge de iOS. */
    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = WidgetSnapshotStore.from(context)
        provideContent {
            val revision = widgetRevision()
            val state = remember(revision) { DayWidgetState(store.loadDay(), store.hideAmounts, Instant.now()) }
            DayWidgetContent(state)
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val MEDIUM = DpSize(250.dp, 110.dp)
        val LARGE = DpSize(250.dp, 250.dp)

        /** `DayTimelineProvider.preview` de iOS. */
        val preview = DayWidgetSnapshot(
            todaySpent = 24.50, todayCount = 3, monthSpent = 612.40, monthLeft = 487.60,
            recent = listOf(
                DayWidgetSnapshot.Recent("1", "Café La Esquina", "☕", 4.50, false),
                DayWidgetSnapshot.Recent("2", "Supermercado", "🛒", 18.00, false),
                DayWidgetSnapshot.Recent("3", "Salario", "💰", 1100.0, true),
                DayWidgetSnapshot.Recent("4", "Streaming", "📺", 9.99, false),
                DayWidgetSnapshot.Recent("5", "Gasolina", "🚗", 30.0, false),
            ),
            updatedAt = 0,
        )
    }
}

class DayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DayWidget()
}

/** El botón del ojo: muestra u oculta los montos (`ToggleWidgetAmountsIntent`). */
class ToggleWidgetAmountsAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val store = WidgetSnapshotStore.from(context)
        store.hideAmounts = !store.hideAmounts
        MonAviWidgets.amountsVisibilityChanged(context)
    }
}

@Composable
internal fun DayWidgetContent(state: DayWidgetState) {
    val context = LocalContext.current
    val size = LocalSize.current
    Box(
        modifier = GlanceModifier.widgetContainer().padding(14.dp).clickable(openAppAction(context)),
        contentAlignment = if (state.snapshot == null) Alignment.Center else Alignment.TopStart,
    ) {
        val snapshot = state.snapshot
        when {
            snapshot == null -> DayEmpty()
            size.width < DayWidget.MEDIUM.width -> DaySmall(snapshot, state)
            size.height < DayWidget.LARGE.height -> DayMedium(snapshot, state)
            else -> DayLarge(snapshot, state)
        }
    }
}

// MARK: - Tamaños

@Composable
private fun DaySmall(snapshot: DayWidgetSnapshot, state: DayWidgetState) {
    Column(modifier = GlanceModifier.fillMaxSize()) {
        DayHeader(state, showCount = false)
        Spacer(GlanceModifier.defaultWeight())
        Stat("Hoy", money(snapshot.todaySpent(state.now), state), big = true)
        Spacer(GlanceModifier.height(6.dp))
        val left = snapshot.monthLeft
        if (left != null) {
            Stat("Te queda", money(left, state), color = leftColor(left))
        } else {
            Stat("Mes", money(snapshot.monthSpent, state))
        }
    }
}

@Composable
private fun DayMedium(snapshot: DayWidgetSnapshot, state: DayWidgetState) {
    Column(modifier = GlanceModifier.fillMaxSize()) {
        DayHeader(state, showCount = true)
        Spacer(GlanceModifier.height(10.dp))
        StatsRow(snapshot, state)
        Spacer(GlanceModifier.defaultWeight())
        DayButtons()
    }
}

@Composable
private fun DayLarge(snapshot: DayWidgetSnapshot, state: DayWidgetState) {
    Column(modifier = GlanceModifier.fillMaxSize()) {
        DayHeader(state, showCount = true)
        Spacer(GlanceModifier.height(10.dp))
        StatsRow(snapshot, state)
        Spacer(GlanceModifier.height(10.dp))
        Text("Recientes", style = WidgetType.style(WidgetType.caption, WidgetColors.secondary, FontWeight.Medium))
        Spacer(GlanceModifier.height(7.dp))
        if (snapshot.recent.isEmpty()) {
            Text(
                "Todavía no tienes movimientos este mes.",
                style = WidgetType.style(WidgetType.caption, WidgetColors.secondary),
                modifier = GlanceModifier.fillMaxWidth(),
            )
        }
        snapshot.recent.forEach { item ->
            Row(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(item.emoji, style = WidgetType.style(WidgetType.caption))
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    item.title,
                    style = WidgetType.style(WidgetType.caption, weight = FontWeight.Medium),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    WidgetFormat.signedMoney(item, state.hideAmounts),
                    style = WidgetType.style(
                        WidgetType.caption,
                        if (item.isIncome) WidgetColors.brand else WidgetColors.label,
                        FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        DayButtons()
    }
}

// MARK: - Piezas

@Composable
private fun DayHeader(state: DayWidgetState, showCount: Boolean) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.size(8.dp).background(ImageProvider(R.drawable.widget_dot_brand))) {}
        Spacer(GlanceModifier.width(6.dp))
        Text("MonAvi", style = WidgetType.style(WidgetType.caption, weight = FontWeight.Bold))
        Spacer(GlanceModifier.defaultWeight())
        Image(
            provider = ImageProvider(if (state.hideAmounts) R.drawable.ic_widget_eye_off else R.drawable.ic_widget_eye),
            contentDescription = if (state.hideAmounts) "Mostrar montos" else "Ocultar montos",
            colorFilter = ColorFilter.tint(WidgetColors.secondary),
            modifier = GlanceModifier.size(18.dp).clickable(actionRunCallback<ToggleWidgetAmountsAction>()),
        )
        if (showCount) {
            Spacer(GlanceModifier.width(6.dp))
            Text(
                WidgetFormat.movementCount(stateCount(state)),
                style = WidgetType.style(WidgetType.caption2, WidgetColors.secondary),
            )
        }
    }
}

private fun stateCount(state: DayWidgetState): Int = state.snapshot?.todayCount(state.now) ?: 0

@Composable
private fun StatsRow(snapshot: DayWidgetSnapshot, state: DayWidgetState) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Stat("Hoy", money(snapshot.todaySpent(state.now), state))
        StatDivider()
        Stat("Mes", money(snapshot.monthSpent, state))
        val left = snapshot.monthLeft
        if (left != null) {
            StatDivider()
            Stat("Te queda", money(left, state), color = leftColor(left))
        }
    }
}

@Composable
private fun RowScope.StatDivider() {
    Box(GlanceModifier.padding(horizontal = 8.dp)) {
        Box(GlanceModifier.width(1.dp).height(30.dp).background(WidgetColors.separator)) {}
    }
}

@Composable
private fun RowScope.Stat(label: String, value: String, big: Boolean = false, color: ColorProvider = WidgetColors.label) {
    Column(modifier = GlanceModifier.defaultWeight()) { StatTexts(label, value, big, color) }
}

@Composable
private fun ColumnScope.Stat(label: String, value: String, big: Boolean = false, color: ColorProvider = WidgetColors.label) {
    Column(modifier = GlanceModifier.fillMaxWidth()) { StatTexts(label, value, big, color) }
}

@Composable
private fun StatTexts(label: String, value: String, big: Boolean, color: ColorProvider) {
    Text(label, style = WidgetType.style(WidgetType.caption2, WidgetColors.secondary))
    Text(
        value,
        style = WidgetType.style(if (big) WidgetType.title3 else WidgetType.subheadline, color, FontWeight.Bold),
        maxLines = 1,
    )
}

/** "Voz" (monavi://voice) y "Agregar" (monavi://add). */
@Composable
private fun DayButtons() {
    val context = LocalContext.current
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Pill(
            text = "Voz",
            icon = R.drawable.ic_widget_mic,
            background = R.drawable.widget_pill_brand_soft,
            content = WidgetColors.brand,
            modifier = GlanceModifier.defaultWeight().clickable(openUrlAction(context, WidgetLinks.VOICE)),
        )
        Spacer(GlanceModifier.width(8.dp))
        Pill(
            text = "Agregar",
            icon = R.drawable.ic_widget_add,
            background = R.drawable.widget_pill_brand,
            content = WidgetColors.white,
            modifier = GlanceModifier.defaultWeight().clickable(openUrlAction(context, WidgetLinks.ADD)),
        )
    }
}

@Composable
private fun Pill(text: String, icon: Int, background: Int, content: ColorProvider, modifier: GlanceModifier) {
    Row(
        modifier = modifier.background(ImageProvider(background)).padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(content),
            modifier = GlanceModifier.size(14.dp),
        )
        Spacer(GlanceModifier.width(4.dp))
        Text(text, style = WidgetType.style(WidgetType.caption, content, FontWeight.Medium))
    }
}

@Composable
private fun DayEmpty() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_trend),
            contentDescription = null,
            colorFilter = ColorFilter.tint(WidgetColors.brand),
            modifier = GlanceModifier.size(20.dp),
        )
        Spacer(GlanceModifier.height(6.dp))
        Text(
            "Abre MonAvi para ver tu día",
            style = TextStyle(fontSize = WidgetType.caption2, color = WidgetColors.secondary, textAlign = TextAlign.Center),
        )
    }
}

private fun money(value: Double, state: DayWidgetState): String = WidgetFormat.money(value, state.hideAmounts)

private fun leftColor(left: Double): ColorProvider = if (left < 0) WidgetColors.alert else WidgetColors.brand
