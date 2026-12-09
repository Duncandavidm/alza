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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import app.monavi.R
import androidx.glance.text.Text

// Port de MonAviWidget/InvoiceScanWidget.swift: "Escanear factura". Tocarlo abre MonAvi directo
// en la cámara (monavi://scan). No necesita datos. Android no tiene widgets en la pantalla
// bloqueada del teléfono ni el Centro de control: solo el tamaño systemSmall de inicio.

class InvoiceScanWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { InvoiceScanContent() }
    }
}

class InvoiceScanWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = InvoiceScanWidget()
}

@Composable
internal fun InvoiceScanContent() {
    val context = LocalContext.current
    // El degradado de marca (de #00A585 a #085947, arriba-izquierda → abajo-derecha) como fondo.
    Column(
        modifier = GlanceModifier
            .widgetContainer(R.drawable.widget_scan_background)
            .padding(16.dp)
            .clickable(openUrlAction(context, WidgetLinks.SCAN))
            .semantics { contentDescription = "Escanear factura" },
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_qr),
            contentDescription = null,
            colorFilter = ColorFilter.tint(WidgetColors.white),
            modifier = GlanceModifier.size(34.dp),
        )
        Spacer(GlanceModifier.defaultWeight())
        Text("Escanear factura", style = WidgetType.style(WidgetType.headline, WidgetColors.white, FontWeight.Bold), maxLines = 1)
        Spacer(GlanceModifier.height(2.dp))
        Text("y gana cashback", style = WidgetType.style(WidgetType.caption, WidgetColors.whiteSoft))
    }
}
