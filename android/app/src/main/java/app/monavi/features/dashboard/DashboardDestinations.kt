package app.monavi.features.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import app.monavi.data.Backend
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.PaymentAdviceItem
import app.monavi.features.bills.BillsEntry
import app.monavi.features.bills.PaymentAdviceEntry
import app.monavi.features.budgets.AddBudgetEntry
import app.monavi.features.budgets.BudgetDetailByIdEntry
import app.monavi.features.dgi.DgiConsentEntry
import app.monavi.features.dgi.DgiScanEntry
import app.monavi.features.insights.FinancialHealthEntry
import app.monavi.features.insights.SpendingInsightsEntry
import app.monavi.features.rewards.PointsEntry
import app.monavi.features.savings.QuickSavingsContributionSheet
import app.monavi.features.savings.SavingsGoalsEntry
import app.monavi.features.settings.IncomeVerificationScreen
import app.monavi.features.settings.SettingsScreen

/**
 * Pantallas de otros grupos que Hoy abre, ya conectadas a las reales (igual que
 * DayJournalView.swift: `NavigationLink`/`navigationDestination` = push con `onBack`;
 * `.sheet` = hoja con `onDismiss`). Las pruebas pueden pasar otras.
 */
@Immutable
class DashboardDestinations(
    /** SettingsView (grupo F). Hoy la empuja desde el engrane del encabezado (con «atrás»). */
    val settings: @Composable (onBack: () -> Unit) -> Unit = { onBack -> SettingsScreen(onBack = onBack) },
    /** PointsHubView ("Canjear premios", el regalo de la barra) — grupo E. Push. */
    val pointsHub: @Composable (onBack: () -> Unit) -> Unit = { PointsEntry(onBack = it) },
    /**
     * ScanInvoiceView (grupo E, con el permiso de la DGI si aún falta). `linkTo` = el gasto recién
     * anotado al que se une la factura (null desde el botón de escanear). Hoja: `onDismiss` al terminar.
     */
    val invoiceScan: @Composable (linkTo: FinanceTransaction?, onDismiss: () -> Unit) -> Unit = { linkTo, onDismiss ->
        DgiScanEntry(linkTo = linkTo, onFinished = onDismiss)
    },
    /** DgiConsentView (grupo E): se muestra antes del primer escaneo. `onAccepted` sigue al escáner. */
    val dgiConsent: @Composable (onAccepted: () -> Unit, onDismiss: () -> Unit) -> Unit = { onAccepted, onDismiss ->
        DgiConsentEntry(onAccepted = onAccepted, onDismiss = onDismiss)
    },
    /** AddBudgetView (grupo C), hoja. `progresses` = los presupuestos que Hoy ya cargó. */
    val addBudget: @Composable (progresses: List<BudgetProgress>, onDismiss: () -> Unit) -> Unit = { progresses, onDismiss ->
        AddBudgetEntry(onDismiss = onDismiss, progresses = progresses)
    },
    /** BudgetDetailSheet (grupo C), hoja. */
    val budgetDetail: @Composable (budgetId: String, progresses: List<BudgetProgress>, onDismiss: () -> Unit) -> Unit = { budgetId, progresses, onDismiss ->
        BudgetDetailByIdEntry(budgetId = budgetId, onDismiss = onDismiss, progresses = progresses)
    },
    /** BillsView (grupo C). Push. */
    val bills: @Composable (onBack: () -> Unit) -> Unit = { BillsEntry(onBack = it) },
    /** PaymentAdviceView (grupo C): consejo de pagos después de anotar un ingreso. Hoja. */
    val paymentAdvice: @Composable (advice: String, items: List<PaymentAdviceItem>, onDismiss: () -> Unit) -> Unit = { advice, items, onDismiss ->
        val userId = currentUserId() ?: Backend.userId
        if (userId != null) {
            PaymentAdviceEntry(advice = advice, items = items, userId = userId, onDismiss = onDismiss)
        } else {
            LaunchedEffect(Unit) { onDismiss() }
        }
    },
    /** SavingsGoalsView (grupo D). Push. */
    val savingsGoals: @Composable (onBack: () -> Unit) -> Unit = { SavingsGoalsEntry(onBack = it) },
    /** QuickSavingsContributionView ("Aportar a meta", grupo D). Hoja. */
    val savingsContribution: @Composable (onDismiss: () -> Unit) -> Unit = { QuickSavingsContributionSheet(onDismiss = it) },
    /** FinancialHealthView (grupo D). Push. */
    val financialHealth: @Composable (onBack: () -> Unit) -> Unit = { FinancialHealthEntry(onBack = it) },
    /** SpendingInsightsView (grupo D). Push. */
    val spendingInsights: @Composable (onBack: () -> Unit) -> Unit = { SpendingInsightsEntry(onBack = it) },
    /** IncomeVerificationView (features/settings). Push. */
    val incomeVerification: @Composable (onBack: () -> Unit) -> Unit = { IncomeVerificationScreen(onBack = it) },
)

val LocalDashboardDestinations = staticCompositionLocalOf { DashboardDestinations() }
