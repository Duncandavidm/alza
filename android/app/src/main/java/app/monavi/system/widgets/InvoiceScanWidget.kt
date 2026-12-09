package app.monavi.system.widgets

import android.content.Context
import androidx.compose.runtime.Composable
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
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import app.monavi.R
import androidx.glance.text.Text
import app.monavi.core.i18n.tr

// Port de MonAviWidget/InvoiceScanWidget.swift: "Escanear factura". Tocarlo abre MonAvi directo
// en la cámara (monavi://scan). No necesita datos. Android no tiene widgets en la pantalla
// bloqueada del teléfono ni el Centro de control: solo el tamaño systemSmall de inicio.

class InvoiceScanWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            widgetRevision()
            InAppLanguage { InvoiceScanContent() }
        }
    }
}

class InvoiceScanWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = InvoiceScanWidget()
}

@Composable
internal fun InvoiceScanContent() {
    val context = LocalContext.current
    // En celdas angostas (~110dp) la letra baja un punto para que entre "Escanear factura".
    val narrow = LocalSize.current.width < 140.dp
    // El degradado de marca (de #00A585 a #085947, arriba-izquierda → abajo-derecha) como fondo.
    Column(
        modifier = GlanceModifier
            .widgetContainer(R.drawable.widget_scan_background)
            .padding(if (narrow) 12.dp else 16.dp)
            .clickable(openUrlAction(context, WidgetLinks.SCAN))
            .semantics { contentDescription = tr("Escanear factura") },
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_qr),
            contentDescription = null,
            colorFilter = ColorFilter.tint(WidgetColors.white),
            modifier = GlanceModifier.size(if (narrow) 28.dp else 34.dp),
        )
        Spacer(GlanceModifier.defaultWeight())
        Text(
            tr("Escanear factura"),
            style = WidgetType.style(if (narrow) WidgetType.subheadline else WidgetType.headline, WidgetColors.white, FontWeight.Bold),
            maxLines = 2,
        )
        Spacer(GlanceModifier.height(2.dp))
        Text(tr("y gana cashback"), style = WidgetType.style(if (narrow) WidgetType.caption2 else WidgetType.caption, WidgetColors.whiteSoft), maxLines = 1)
    }
}
