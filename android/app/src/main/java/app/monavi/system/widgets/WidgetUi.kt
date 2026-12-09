package app.monavi.system.widgets

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.fillMaxSize
import androidx.glance.text.FontWeight
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.monavi.MainActivity
import app.monavi.R
import app.monavi.core.i18n.AppLanguage
import app.monavi.ui.theme.DarkMonAviColors
import app.monavi.ui.theme.LightMonAviColors
import app.monavi.ui.theme.MonAviBrand

// Piezas compartidas por los tres widgets: colores de la marca (ui/theme), tipografía al estilo
// de iOS (caption, subheadline…) y los toques que abren la app.

/** Colores de los widgets: los de la app en modo claro y oscuro (sigue el modo del sistema). */
internal object WidgetColors {
    val label = ColorProvider(day = LightMonAviColors.label, night = DarkMonAviColors.label)
    val secondary = ColorProvider(day = LightMonAviColors.secondaryLabel, night = DarkMonAviColors.secondaryLabel)
    val separator = ColorProvider(day = LightMonAviColors.separator, night = DarkMonAviColors.separator)
    val track = ColorProvider(day = Color.Gray.copy(alpha = 0.2f), night = Color.Gray.copy(alpha = 0.3f))
    val brand = ColorProvider(MonAviBrand.primary)
    val alert = ColorProvider(MonAviBrand.alert)
    val white = ColorProvider(Color.White)
    val whiteSoft = ColorProvider(Color.White.copy(alpha = 0.85f))
}

/** Tamaños de letra de iOS (Dynamic Type por defecto). */
internal object WidgetType {
    val caption2: TextUnit = 11.sp
    val caption: TextUnit = 12.sp
    val footnote: TextUnit = 13.sp
    val subheadline: TextUnit = 15.sp
    val headline: TextUnit = 17.sp
    val title3: TextUnit = 20.sp

    fun style(size: TextUnit, color: ColorProvider = WidgetColors.label, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontSize = size, fontWeight = weight, color = color)
}

/** Fondo del widget: redondeado en todas las versiones (en Android 12+ además lo recorta el sistema). */
internal fun GlanceModifier.widgetContainer(background: Int = R.drawable.widget_background): GlanceModifier =
    fillMaxSize()
        .appWidgetBackground()
        .background(ImageProvider(background))
        .cornerRadius(20.dp)

/** Abre la app en un enlace monavi:// (scan, add, voice), como `Link(destination:)` de iOS. */
internal fun openUrlAction(context: Context, url: String): Action =
    actionStartActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(url), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    )

/** Tocar el widget sin enlace: abre MonAvi donde estaba (el toque por defecto de WidgetKit). */
internal fun openAppAction(context: Context): Action =
    actionStartActivity(
        Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

/** Enlaces que abren los widgets (CFBundleURLTypes de iOS; ver AndroidManifest). */
internal object WidgetLinks {
    const val ADD = "monavi://add"
    const val VOICE = "monavi://voice"
    const val SCAN = "monavi://scan"
}

/** Vuelve a leer los snapshots cada vez que la app escribe uno ([MonAviWidgets.revision]). */
@Composable
internal fun widgetRevision(): Int {
    val revision by MonAviWidgets.revision.collectAsState()
    return revision
}

/**
 * Pinta el widget en el idioma de la app. Al cambiar de idioma, `reloadAll()` sube la revisión y
 * el contenido se arma de nuevo (con `key`), así ningún texto se queda en el idioma anterior.
 */
@Composable
internal fun InAppLanguage(content: @Composable () -> Unit) {
    key(AppLanguage.current) { content() }
}
