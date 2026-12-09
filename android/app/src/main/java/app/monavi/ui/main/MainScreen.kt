package app.monavi.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.monavi.features.insights.InsightsScreen
import app.monavi.features.budgets.BudgetsEntry
import app.monavi.ui.components.MonAviTab
import app.monavi.ui.components.MonAviTabBar
import app.monavi.ui.components.MonAviTabBarDefaults
import app.monavi.ui.components.TabBarStyle
import app.monavi.features.settings.SettingsScreen
import app.monavi.features.summary.SummaryEntry
import app.monavi.ui.theme.MonAviTheme
import app.monavi.features.dashboard.DashboardScreen
import app.monavi.features.dashboard.AppOverlays
import app.monavi.features.insights.AIConsentHost
import app.monavi.features.insights.LocalAIConsentHostMounted

/**
 * Las 5 pestañas de iOS (DashboardTabView.swift), en el mismo orden y con los mismos textos.
 * Iconos: el de Material más parecido a cada SF Symbol.
 */
val MainTabs = listOf(
    MonAviTab("Hoy", Icons.AutoMirrored.Filled.MenuBook), // book.fill
    MonAviTab("Resumen", Icons.Filled.PieChart), // chart.pie.fill
    MonAviTab("Presupuestos", Icons.Filled.AccountBalanceWallet), // wallet.pass.fill
    MonAviTab("Análisis", Icons.Filled.AutoAwesome), // sparkles
    MonAviTab("Ajustes", Icons.Filled.Settings), // gearshape.fill
)

/**
 * La app con sesión (DashboardTabView.swift + lo que RootView pone encima de ella): las 5 pestañas,
 * las fiestas y «¿Te pagas primero?» (`AppOverlays`) y la hoja de permiso de IA (`AIConsentHost`).
 * Todo se monta una sola vez aquí; los hosts de las pantallas no se dibujan otra vez debajo.
 */
@Composable
fun MainScreen(tabBarStyle: TabBarStyle = TabBarStyle.Glass) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    AppOverlays {
        CompositionLocalProvider(LocalAIConsentHostMounted provides true) {
            MainShell(selected = selected, onSelect = { selected = it }, tabBarStyle = tabBarStyle) { index ->
                when (index) {
                    0 -> DashboardScreen()
                    1 -> SummaryEntry()
                    2 -> BudgetsEntry()
                    3 -> InsightsScreen()
                    else -> SettingsScreen()
                }
            }
        }
    }
    AIConsentHost()
}

/**
 * El armazón de pestañas sin pantallas (para capturas y pruebas): contenido arriba, barra de
 * iOS encima, abajo. Cada pestaña conserva su estado al cambiar, como la `TabView` de iOS.
 */
@Composable
fun MainShell(
    selected: Int,
    onSelect: (Int) -> Unit,
    tabBarStyle: TabBarStyle = TabBarStyle.Glass,
    content: @Composable (Int) -> Unit,
) {
    val holder = rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground)) {
        Box(Modifier.fillMaxSize().padding(bottom = MonAviTabBarDefaults.contentBottomPadding(tabBarStyle))) {
            holder.SaveableStateProvider(selected) { content(selected) }
        }
        MonAviTabBar(
            tabs = MainTabs,
            selectedIndex = selected,
            onSelect = onSelect,
            style = tabBarStyle,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
