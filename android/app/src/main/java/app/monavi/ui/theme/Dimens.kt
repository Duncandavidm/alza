package app.monavi.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Espaciados y medidas de iOS (1 pt = 1 dp). Los valores son los que más se repiten en
 * las pantallas de iOS (`spacing: 10/8/12/4/2/6`, `.padding(12/16/20/24)`).
 */
object MonAviSpacing {
    val xxxs = 2.dp
    val xxs = 4.dp
    val xs = 6.dp
    val s = 8.dp
    val sm = 10.dp   // el `spacing:` más usado en iOS
    val m = 12.dp
    val ml = 14.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 28.dp
}

object MonAviDimens {
    /** Margen lateral estándar de iOS en iPhone (ScrollView/List). */
    val screenPadding = 16.dp

    /** Mínimo táctil de Apple (y alto de tecla del teclado de monto). */
    val minTouch = 44.dp

    /** Alto del campo de contraseña / campos grandes. */
    val fieldHeight = 50.dp

    /** Separador "hairline" de iOS (1 px a 3x). */
    val hairline = 0.33.dp

    // Barra de pestañas
    /** Barra clásica (iOS 17/18): 49 pt sobre el área segura. */
    val tabBarClassicHeight = 49.dp

    /** Barra flotante "Liquid Glass" (iOS 26). */
    val tabBarGlassHeight = 62.dp
    val tabBarGlassSideInset = 20.dp
    val tabBarIcon = 24.dp

    // Lista agrupada (insetGrouped)
    val listRowMinHeight = 44.dp
    val listRowHorizontalPadding = 16.dp
    val listSectionSpacing = 20.dp
}
