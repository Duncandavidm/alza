package app.monavi.features.dashboard

import androidx.activity.compose.BackHandler
import app.monavi.data.model.PaymentAdviceItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import app.monavi.features.settings.ComingSoonScreen
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IncomeVerificationScreen
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.SettingsDestinations
import app.monavi.features.settings.SettingsScreen
import app.monavi.features.settings.SheetNavBar

/**
 * Pantallas de otros grupos que Hoy abre. Cada una arranca como "Próximamente"; el
 * integrador pasa las reales al crear `DashboardScreen(destinations = …)`.
 *
 * Las de tipo "push" reciben `onBack`; las hojas reciben `onDismiss`.
 */
@Immutable
class DashboardDestinations(
    /** SettingsView (grupo F). Hoy la empuja desde el engrane del encabezado. */
    val settings: @Composable (onBack: () -> Unit) -> Unit = { onBack ->
        BackHandler(onBack = onBack)
        SettingsScreen(SettingsDestinations(accounts = { AccountsEntry(onBack = it) }))
    },
    /** PointsHubView ("Canjear premios", el regalo de la barra) — grupo E. */
    val pointsHub: @Composable (onBack: () -> Unit) -> Unit = { ComingSoonScreen("Cashback", it, Icons.Filled.CardGiftcard) },
    /**
     * ScanInvoiceView (grupo E). `linkTo` = id del gasto recién anotado al que se une la factura
     * (null desde el botón de escanear). Hoja: `onDismiss` al terminar.
     */
    val invoiceScan: @Composable (linkTo: String?, onDismiss: () -> Unit) -> Unit = { _, onDismiss ->
        SheetPlaceholder("Escanear factura", onDismiss)
    },
    /** DgiConsentView (grupo E): se muestra antes del primer escaneo. `onAccepted` sigue al escáner. */
    val dgiConsent: @Composable (onAccepted: () -> Unit, onDismiss: () -> Unit) -> Unit = { _, onDismiss ->
        SheetPlaceholder("Facturas DGI", onDismiss)
    },
    /** AddBudgetView (grupo C), hoja. */
    val addBudget: @Composable (onDismiss: () -> Unit) -> Unit = { SheetPlaceholder("Nuevo presupuesto", it) },
    /** BudgetDetailSheet (grupo C), hoja. */
    val budgetDetail: @Composable (budgetId: String, onDismiss: () -> Unit) -> Unit = { _, onDismiss -> SheetPlaceholder("Presupuesto", onDismiss) },
    /** BillsView (grupo C). */
    val bills: @Composable (onBack: () -> Unit) -> Unit = { ComingSoonScreen("Cuentas por pagar", it, Icons.Filled.Inbox) },
    /** PaymentAdviceView (grupo C): consejo de pagos después de anotar un ingreso. Hoja. */
    val paymentAdvice: @Composable (advice: String, items: List<PaymentAdviceItem>, onDismiss: () -> Unit) -> Unit = { _, _, onDismiss ->
        SheetPlaceholder("¿Qué pagar primero?", onDismiss)
    },
    /** SavingsGoalsView (grupo D). */
    val savingsGoals: @Composable (onBack: () -> Unit) -> Unit = { ComingSoonScreen("Metas de ahorro", it, Icons.Filled.TrackChanges) },
    /** QuickSavingsContributionView ("Aportar a meta", grupo D). Hoja. */
    val savingsContribution: @Composable (onDismiss: () -> Unit) -> Unit = { SheetPlaceholder("Aportar a meta", it) },
    /** FinancialHealthView (grupo D). */
    val financialHealth: @Composable (onBack: () -> Unit) -> Unit = { ComingSoonScreen("Tu salud financiera", it, Icons.Filled.Favorite) },
    /** SpendingInsightsView (grupo D). */
    val spendingInsights: @Composable (onBack: () -> Unit) -> Unit = { ComingSoonScreen("¿En qué se va tu dinero?", it, Icons.Filled.Insights) },
    /** IncomeVerificationView: ya existe en features/settings. */
    val incomeVerification: @Composable (onBack: () -> Unit) -> Unit = { IncomeVerificationScreen(onBack = it) },
)

@Composable
private fun SheetPlaceholder(title: String, onDismiss: () -> Unit) {
    IosSheet(onDismissRequest = onDismiss) {
        SheetNavBar(title, leading = { GlassTextButton("Cerrar", onDismiss) })
        ComingSoonScreen(title, onBack = null, icon = placeholderIcon(title), inline = true)
    }
}

private fun placeholderIcon(title: String) = when (title) {
    "Escanear factura", "Facturas DGI" -> Icons.Filled.QrCodeScanner
    "Nuevo presupuesto", "Presupuesto" -> Icons.Filled.BarChart
    "Aportar a meta" -> Icons.Filled.Savings
    else -> Icons.AutoMirrored.Filled.ReceiptLong
}

val LocalDashboardDestinations = staticCompositionLocalOf { DashboardDestinations() }
