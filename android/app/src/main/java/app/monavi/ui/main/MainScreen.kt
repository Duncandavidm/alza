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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.monavi.core.i18n.tr
import app.monavi.features.insights.InsightsScreen
import app.monavi.features.budgets.BudgetsEntry
import app.monavi.features.bankalerts.DetectedMovementsHost
import app.monavi.ui.components.MonAviTab
import app.monavi.ui.components.MonAviTabBar
import app.monavi.ui.components.MonAviTabBarDefaults
import app.monavi.ui.components.TabBarStyle
import app.monavi.features.settings.SettingsScreen
import app.monavi.features.summary.SummaryEntry
import app.monavi.ui.theme.MonAviTheme
import app.monavi.system.reminders.ReminderHost
import app.monavi.features.dashboard.DashboardScreen
import app.monavi.features.dashboard.AppOverlays
import app.monavi.features.dashboard.DashboardAlert
import app.monavi.features.dashboard.DialogButton
import app.monavi.features.dashboard.HoyRequests
import app.monavi.features.dgi.DgiScanEntry
import app.monavi.features.insights.AIConsentHost
import app.monavi.features.insights.LocalAIConsentHostMounted
import app.monavi.core.dgi.InvoiceScanRequest
import app.monavi.core.dgi.QuickAddRequest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Duration
import java.time.Instant

/**
 * Las 5 pestañas de iOS (DashboardTabView.swift), en el mismo orden y con los mismos textos.
 * Iconos: el de Material más parecido a cada SF Symbol.
 */
val MainTabs: List<MonAviTab> get() = listOf(
    MonAviTab(tr("Hoy"), Icons.AutoMirrored.Filled.MenuBook), // book.fill
    MonAviTab(tr("Resumen"), Icons.Filled.PieChart), // chart.pie.fill
    MonAviTab(tr("Presupuestos"), Icons.Filled.AccountBalanceWallet), // wallet.pass.fill
    MonAviTab(tr("Análisis"), Icons.Filled.AutoAwesome), // sparkles
    MonAviTab(tr("Ajustes"), Icons.Filled.Settings), // gearshape.fill
)

/**
 * La app con sesión (DashboardTabView.swift + lo que RootView pone encima de ella): las 5 pestañas,
 * las fiestas y «¿Te pagas primero?» (`AppOverlays`), la hoja de permiso de IA (`AIConsentHost`), y
 * el escáner de facturas pedido desde fuera (monavi://scan o una factura compartida). Todo se monta
 * una sola vez aquí; los hosts de las pantallas no se dibujan otra vez debajo.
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
    ExternalRequestsHost(onOpenToday = { selected = 0 })
    // «Pago detectado»: tocar la notificación abre su revisión (features/bankalerts).
    DetectedMovementsHost()
    // Avisos locales: permiso (una vez) y lo que abre el aviso tocado.
    ReminderHost()
}

/** Factura pedida desde fuera, con lo ya leído del archivo compartido (si llegó así). */
private data class ExternalScan(val payload: String?, val id: Long = System.nanoTime())

/**
 * Lo que DashboardTabView atiende al aparecer y al volver a la app: el escáner (monavi://scan o
 * "Compartir → MonAvi"), el aviso si el archivo no traía el QR, y Anotar (monavi://add,
 * monavi://voice o el pedido guardado de QuickAddRequest), que se abre en Hoy.
 */
@Composable
private fun ExternalRequestsHost(onOpenToday: () -> Unit) {
    val router = AppLinks.router
    val revision = AppLinks.revision
    var scan by remember { mutableStateOf<ExternalScan?>(null) }

    fun presentPending() {
        val payload = router.sharedInvoicePayload
        if (payload != null || InvoiceScanRequest.consume()) {
            router.sharedInvoicePayload = null
            scan = ExternalScan(payload)
        }
        // Captura por voz (iOS: VoiceCaptureView) → Anotar en Hoy escuchando de una vez.
        if (router.consumeVoiceCaptureRequest()) {
            onOpenToday()
            HoyRequests.pendingQuickAdd = HoyRequests.QuickAdd(voice = true)
        }
        val requestedAt = router.quickAddRequestedAt
        val fromWidget = requestedAt != null && Duration.between(requestedAt, Instant.now()).seconds < 120
        router.quickAddRequestedAt = null
        if (fromWidget || QuickAddRequest.consume()) {
            onOpenToday()
            HoyRequests.pendingQuickAdd = HoyRequests.QuickAdd(voice = false)
        }
    }

    LaunchedEffect(revision) { presentPending() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) presentPending() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    scan?.let { current ->
        key(current.id) {
            DgiScanEntry(payload = current.payload, onFinished = { if (scan == current) scan = null })
        }
    }

    router.sharedInvoiceError?.let { message ->
        DashboardAlert(
            title = tr("No encontramos la factura"),
            message = message,
            buttons = listOf(
                DialogButton(tr("Escanear con la cámara")) {
                    router.sharedInvoiceError = null
                    AppLinks.requestScan()
                },
                DialogButton(tr("Cerrar"), cancel = true) { AppLinks.clearSharedInvoiceError() },
            ),
            onDismissRequest = { AppLinks.clearSharedInvoiceError() },
        )
    }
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
