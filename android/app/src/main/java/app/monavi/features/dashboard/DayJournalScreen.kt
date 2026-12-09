package app.monavi.features.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.monavi.core.i18n.tr
import app.monavi.features.bankalerts.DetectedMovementsTodayCard
import app.monavi.core.AppCountry
import app.monavi.core.MonAviCalendar
import app.monavi.core.MonAviStores
import app.monavi.core.MoneyGuard
import app.monavi.core.PrimaryAccount
import app.monavi.core.RecurringAmountParser
import app.monavi.core.recurring.RecurringDetector
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.model.SavingsAvailability
import app.monavi.features.settings.GlassCircleButton
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.SettingsSection
import app.monavi.features.settings.SheetNavBar
import app.monavi.features.settings.TextRow
import app.monavi.ui.components.CelebrationEvent
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.SwipeActionsRow
import app.monavi.ui.components.TransactionRowText
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** Pantallas que Hoy empuja (NavigationLink / navigationDestination de iOS). */
private sealed interface HoyRoute {
    data object Settings : HoyRoute
    data object PointsHub : HoyRoute
    data object Bills : HoyRoute
    data object SavingsGoals : HoyRoute
    data object FinancialHealth : HoyRoute
    data object Spending : HoyRoute
    data object IncomeVerification : HoyRoute
    data object Accounts : HoyRoute
    data class AccountDetail(val account: Account) : HoyRoute
}

/** Hojas de Hoy (una a la vez, como los `.sheet` de iOS). */
private sealed interface HoySheet {
    data class QuickAdd(
        val voice: Boolean = false,
        val existing: FinanceTransaction? = null,
        val initialType: MovementType? = null,
        val initialAccountId: String? = null,
    ) : HoySheet
    data object DebtPayment : HoySheet
    data object SavingsContribution : HoySheet
    data class DgiConsent(val linkTo: FinanceTransaction?) : HoySheet
    data class InvoiceScan(val linkTo: FinanceTransaction?) : HoySheet
    data object AddBudget : HoySheet
    data class BudgetDetail(val budgetId: String) : HoySheet
    data class Transfer(val sourceId: String?) : HoySheet
    data class CardPayment(val debtId: String) : HoySheet
    data class Snooze(val account: Account) : HoySheet
    data class DayClose(val summary: DayCloseSummary) : HoySheet
    data object DatePicker : HoySheet
}

/**
 * Pedidos de fuera para Hoy (iOS: `NotificationRouter.quickAddRequestedAt` y la captura por voz):
 * monavi://add abre Anotar movimiento y monavi://voice lo abre escuchando. Lo llena `MainScreen`;
 * Hoy lo atiende en cuanto está en pantalla.
 */
object HoyRequests {
    data class QuickAdd(val voice: Boolean)

    var pendingQuickAdd by mutableStateOf<QuickAdd?>(null)
}

/** Lo que vive solo en la pantalla (no en el modelo): buscar, "ocultar por ahora", etc. */
class HoyUiState {
    var isSearching by mutableStateOf(false)
    /** Tarjetas cerradas con la X "por ahora": vuelven al salir de la app (como iOS). */
    var hiddenForNow by mutableStateOf<Set<String>>(emptySet())
    var didLoadBudgets by mutableStateOf(false)
    var isClaimingMission by mutableStateOf(false)
    /** Fin del periodo si la suscripción no se renueva (null = no mostrar el aviso). */
    var cancellationEndsAt by mutableStateOf<Instant?>(null)
    var showCancellation by mutableStateOf(false)

    fun hide(key: String) { hiddenForNow = hiddenForNow + key }
}

/** Acciones de Hoy que la pantalla con estado conecta. Todas opcionales para las capturas. */
class HoyActions(
    val onGift: () -> Unit = {},
    val onCloseDay: () -> Unit = {},
    val onBackToToday: () -> Unit = {},
    val onPickDate: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onClearSearch: () -> Unit = {},
    val onCancellation: () -> Unit = {},
    val onOpenHealth: () -> Unit = {},
    val onGuardAction: (MoneyGuard.Warning.Action) -> Unit = {},
    val onConfirmPrimary: (Account) -> Unit = {},
    val onChoosePrimary: () -> Unit = {},
    val onVerifyIncome: () -> Unit = {},
    val onQuickAdd: () -> Unit = {},
    val onVoice: () -> Unit = {},
    val onScanInvoice: () -> Unit = {},
    val onAddBudget: () -> Unit = {},
    val onClaimMission: () -> Unit = {},
    val onSeeAllAccounts: () -> Unit = {},
    val onOpenAccount: (Account) -> Unit = {},
    val onOpenSavings: () -> Unit = {},
    val onSelectBudget: (String) -> Unit = {},
    val onPayCard: (String) -> Unit = {},
    val onTransferSavings: (Account) -> Unit = {},
    val onSnoozeSavings: (Account) -> Unit = {},
    val onAcceptSuggestion: (RecurringDetector.Suggestion, BigDecimal?) -> Unit = { _, _ -> },
    val onOtherSuggestionAmount: (RecurringDetector.Suggestion) -> Unit = {},
    val onDismissSuggestion: (RecurringDetector.Suggestion) -> Unit = {},
    val onOpenBills: () -> Unit = {},
    val onConfirmRecurring: (RecurringTransaction) -> Unit = {},
    val onOtherRecurringAmount: (RecurringTransaction) -> Unit = {},
    val onEdit: (FinanceTransaction) -> Unit = {},
    val onDelete: (FinanceTransaction) -> Unit = {},
    val onDebtPayment: () -> Unit = {},
    val onSavingsContribution: () -> Unit = {},
)

/**
 * Pestaña "Hoy" (DayJournalView.swift): el cuaderno del día con todo lo que Hoy muestra
 * y abre. Las pantallas de otros grupos llegan por [destinations] (por defecto, las pantallas reales).
 */
@Composable
fun DashboardScreen(
    destinations: DashboardDestinations = DashboardDestinations(),
    backend: DashboardBackend = RepositoryDashboardBackend,
) {
    val context = LocalContext.current
    remember { DashboardStores.install(context.applicationContext); true }
    CompositionLocalProvider(LocalDashboardDestinations provides destinations) {
        AppOverlays {
            DayJournalHost(backend)
        }
    }
}

@Composable
private fun DayJournalHost(backend: DashboardBackend) {
    val destinations = LocalDashboardDestinations.current
    val userId = currentUserId()
    val scope = rememberCoroutineScope()
    val model = remember { DayJournalModel(backend) }
    val ui = remember { HoyUiState() }
    var route by remember { mutableStateOf<HoyRoute?>(null) }
    var sheet by remember { mutableStateOf<HoySheet?>(null) }
    var pendingDeletion by remember { mutableStateOf<FinanceTransaction?>(null) }
    var amountPromptItem by remember { mutableStateOf<RecurringTransaction?>(null) }
    var customAmountText by remember { mutableStateOf("") }
    var otherAmountSuggestion by remember { mutableStateOf<RecurringDetector.Suggestion?>(null) }
    var suggestionAmountText by remember { mutableStateOf("") }
    var choosingPrimary by remember { mutableStateOf(false) }
    var missionError by remember { mutableStateOf<String?>(null) }
    var lastActiveDay by remember { mutableStateOf(MonAviCalendar.current.localDate(Instant.now())) }

    suspend fun refresh() {
        val uid = userId ?: return
        model.refresh(uid)
        model.refreshExtras(uid)
        WidgetRefresher.refresh()
    }

    suspend fun refreshBudgetsAndCelebrate() {
        val uid = userId ?: return
        ui.didLoadBudgets = true
        model.lastMonthCelebration(uid)?.let { message ->
            CelebrationCenter.celebrate(CelebrationEvent(emoji = "🎯", title = tr("¡Mes cumplido!"), message = message))
        }
    }

    suspend fun showPreviousDayIfNeeded() {
        val uid = userId ?: return
        if (sheet is HoySheet.DayClose) return
        val summary = model.previousDaySummaryIfNeeded(uid) ?: return
        delay(700)
        if (sheet == null) sheet = HoySheet.DayClose(summary)
    }

    LaunchedEffect(userId) {
        if (userId == null) return@LaunchedEffect
        refresh()
        refreshBudgetsAndCelebrate()
        if (model.suggestedPrimaryId == null) model.suggestedPrimaryId = runCatching { backend.mostUsedAccountId(userId, model.accounts) }.getOrNull()
        showPreviousDayIfNeeded()
    }

    // scenePhase: al volver, si cambió el día se pasa a hoy; al irse, vuelven las tarjetas ocultas.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> ui.hiddenForNow = emptySet()
                Lifecycle.Event.ON_RESUME -> scope.launch {
                    val today = MonAviCalendar.current.localDate(Instant.now())
                    if (today == lastActiveDay) return@launch
                    val wasViewingThatDay = MonAviCalendar.current.localDate(model.selectedDate) == lastActiveDay
                    lastActiveDay = today
                    if (wasViewingThatDay) {
                        model.selectedDate = Instant.now()
                        refresh()
                    }
                    showPreviousDayIfNeeded()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun startInvoiceScan(linkTo: FinanceTransaction?) {
        sheet = if (model.hasDgiConsent) HoySheet.InvoiceScan(linkTo) else HoySheet.DgiConsent(linkTo)
    }

    val actions = HoyActions(
        onGift = { route = HoyRoute.PointsHub },
        onCloseDay = {
            val uid = userId
            if (uid != null) scope.launch {
                model.isClosingDay = true
                val summary = model.closeDaySummary(uid)
                model.isClosingDay = false
                if (summary != null) sheet = HoySheet.DayClose(summary)
            }
        },
        onBackToToday = { model.selectedDate = Instant.now(); scope.launch { refresh() } },
        onPickDate = { sheet = HoySheet.DatePicker },
        onSettings = { route = HoyRoute.Settings },
        onSearch = { ui.isSearching = !ui.isSearching },
        onClearSearch = { model.clearSearch(); ui.isSearching = false },
        onOpenHealth = { route = HoyRoute.FinancialHealth },
        onGuardAction = { action ->
            when (action) {
                is MoneyGuard.Warning.Action.RecordIncome -> sheet = HoySheet.QuickAdd(initialType = MovementType.INGRESO, initialAccountId = action.accountId)
                is MoneyGuard.Warning.Action.OpenBudget -> sheet = HoySheet.BudgetDetail(action.budgetId)
                MoneyGuard.Warning.Action.OpenSpending -> route = HoyRoute.Spending
                MoneyGuard.Warning.Action.OpenBills -> route = HoyRoute.Bills
            }
        },
        onConfirmPrimary = { account -> scope.launch { model.setPrimary(account.id) } },
        onChoosePrimary = { choosingPrimary = true },
        onVerifyIncome = { route = HoyRoute.IncomeVerification },
        onQuickAdd = { sheet = HoySheet.QuickAdd() },
        onVoice = { sheet = HoySheet.QuickAdd(voice = true) },
        onScanInvoice = { startInvoiceScan(null) },
        onAddBudget = { sheet = HoySheet.AddBudget },
        onClaimMission = {
            scope.launch {
                ui.isClaimingMission = true
                model.claimWelcomeMission()
                    .onSuccess { CelebrationCenter.celebrate(CelebrationEvent(emoji = "🎁", title = tr("¡Misión cumplida!"), message = it)) }
                    .onFailure { e ->
                        missionError = (e as? IllegalStateException)?.message?.takeIf { it != "claim" }
                            ?: tr("No se pudo entregar tu premio. Intenta de nuevo.")
                    }
                ui.isClaimingMission = false
            }
        },
        onSeeAllAccounts = { route = HoyRoute.Accounts },
        onOpenAccount = { route = HoyRoute.AccountDetail(it) },
        onOpenSavings = { route = HoyRoute.SavingsGoals },
        onSelectBudget = { sheet = HoySheet.BudgetDetail(it) },
        onPayCard = { sheet = HoySheet.CardPayment(it) },
        onTransferSavings = { sheet = HoySheet.Transfer(it.id) },
        onSnoozeSavings = { sheet = HoySheet.Snooze(it) },
        onAcceptSuggestion = { suggestion, amount -> userId?.let { uid -> scope.launch { model.acceptSuggestion(suggestion, uid, amount) } } },
        onOtherSuggestionAmount = { suggestionAmountText = ""; otherAmountSuggestion = it },
        onDismissSuggestion = { s -> userId?.let { model.dismissSuggestion(s, it) } },
        onOpenBills = { route = HoyRoute.Bills },
        onConfirmRecurring = { item -> userId?.let { uid -> scope.launch { model.confirmRecurring(item, uid, null) } } },
        onOtherRecurringAmount = { customAmountText = ""; amountPromptItem = it },
        onEdit = { sheet = HoySheet.QuickAdd(existing = it) },
        onDelete = { pendingDeletion = it },
        onDebtPayment = { sheet = HoySheet.DebtPayment },
        onSavingsContribution = { sheet = HoySheet.SavingsContribution },
    )

    // monavi://add o monavi://voice: Hoy vuelve a su raíz y abre Anotar (encima de lo que hubiera).
    val externalQuickAdd = HoyRequests.pendingQuickAdd
    LaunchedEffect(externalQuickAdd) {
        val request = externalQuickAdd ?: return@LaunchedEffect
        HoyRequests.pendingQuickAdd = null
        route = null
        sheet = HoySheet.QuickAdd(voice = request.voice)
    }

    LaunchedEffect(model.searchQuery) {
        val uid = userId ?: return@LaunchedEffect
        if (ui.isSearching) model.search(uid)
    }

    AnimatedContent(
        targetState = route,
        transitionSpec = {
            if (targetState != null) {
                slideInHorizontally(tween(300)) { it } togetherWith fadeOut(tween(300))
            } else {
                fadeIn(tween(300)) togetherWith slideOutHorizontally(tween(300)) { it }
            }
        },
        label = "hoy-route",
    ) { current ->
        val back: () -> Unit = { route = null }
        when (current) {
            null -> DayJournalContent(model, ui, actions)
            HoyRoute.Settings -> destinations.settings(back)
            HoyRoute.PointsHub -> destinations.pointsHub(back)
            HoyRoute.Bills -> destinations.bills(back)
            HoyRoute.SavingsGoals -> destinations.savingsGoals(back)
            HoyRoute.FinancialHealth -> destinations.financialHealth(back)
            HoyRoute.Spending -> destinations.spendingInsights(back)
            HoyRoute.IncomeVerification -> destinations.incomeVerification(back)
            HoyRoute.Accounts -> AccountsEntry(onBack = { route = null; scope.launch { refresh() } }, backend = backend)
            is HoyRoute.AccountDetail -> AccountDetailEntry(
                account = current.account,
                onBack = back,
                onChanged = { scope.launch { refresh() } },
                backend = backend,
            )
        }
    }

    // ---- Hojas
    val afterSheet: () -> Unit = { scope.launch { refresh() } }
    when (val current = sheet) {
        null -> Unit
        is HoySheet.QuickAdd -> QuickAddSheet(
            model = model,
            onDismiss = { if (sheet == current) sheet = null; afterSheet() },
            backend = backend,
            autoStartVoice = current.voice,
            existingTransaction = current.existing,
            onScanInvoice = if (current.existing == null && current.initialType == null) { expense -> startInvoiceScan(expense) } else null,
            initialMovementType = current.initialType,
            initialAccountId = current.initialAccountId,
        )
        HoySheet.DebtPayment -> userId?.let { uid ->
            CardPaymentSheet(uid, backend, preselectedDebtId = null, onDone = { sheet = null; afterSheet() }, onDismiss = { sheet = null; afterSheet() }, initialDebts = model.debts, initialAccounts = model.accounts)
        }
        is HoySheet.CardPayment -> userId?.let { uid ->
            CardPaymentSheet(uid, backend, preselectedDebtId = current.debtId, onDone = { sheet = null; afterSheet() }, onDismiss = { sheet = null; afterSheet() }, initialDebts = model.debts, initialAccounts = model.accounts)
        }
        is HoySheet.Transfer -> userId?.let { uid ->
            AccountTransferSheet(uid, backend, preselectedSourceId = current.sourceId, onDone = { sheet = null; afterSheet() }, onDismiss = { sheet = null; afterSheet() }, initialAccounts = model.accounts)
        }
        HoySheet.SavingsContribution -> destinations.savingsContribution { sheet = null; afterSheet() }
        // Al aceptar, el permiso cede su lugar al escáner (iOS: onAccepted() y luego dismiss()).
        is HoySheet.DgiConsent -> destinations.dgiConsent({ sheet = HoySheet.InvoiceScan(current.linkTo) }, { if (sheet == current) sheet = null })
        is HoySheet.InvoiceScan -> destinations.invoiceScan(current.linkTo) { sheet = null; afterSheet() }
        HoySheet.AddBudget -> destinations.addBudget(model.budgets) { sheet = null; afterSheet() }
        is HoySheet.BudgetDetail -> destinations.budgetDetail(current.budgetId, model.budgets) { sheet = null; afterSheet() }
        is HoySheet.DayClose -> DayCloseSummarySheet(current.summary) {
            sheet = null
            userId?.let { model.markDayClosed(it, if (current.summary.headline == null) Instant.now() else MonAviCalendar.current.addDays(Instant.now(), -1)) }
        }
        is HoySheet.Snooze -> SnoozeSheet(
            account = current.account,
            onSave = { date ->
                scope.launch {
                    runCatching { backend.setAvailableOn(date, current.account.id) }
                        .onFailure { model.errorMessage = tr("No se pudo guardar la fecha: %@", it.localizedMessage ?: it) }
                    sheet = null
                    refresh()
                }
            },
            onDismiss = { sheet = null },
        )
        HoySheet.DatePicker -> CalendarDialog(
            date = MonAviCalendar.current.localDate(model.selectedDate),
            onDismiss = { sheet = null },
            onPick = { date ->
                model.selectedDate = MonAviCalendar.current.startOfDay(date)
                sheet = null
                scope.launch { refresh() }
            },
            maxDate = LocalDate.now(),
            confirmTitle = tr("Listo"),
        )
    }

    // ---- Diálogos
    pendingDeletion?.let { transaction ->
        ActionSheet(
            title = TransactionRowText.deleteTitle,
            message = TransactionRowText.deleteMessage(transaction.isFromInvoice),
            actions = listOf(DialogButton(tr("Eliminar"), destructive = true) { pendingDeletion = null; scope.launch { model.delete(transaction) } }),
            onDismissRequest = { pendingDeletion = null },
        )
    }
    amountPromptItem?.let { item ->
        DashboardAlert(
            title = if (item.movementType.isInflow) tr("¿Cuánto recibiste de %@?", item.name) else tr("¿Cuánto pagaste de %@?", item.name),
            message = tr("Lo anotamos con este monto solo esta vez. El de siempre sigue igual."),
            buttons = listOf(
                DialogButton(tr("Cancelar"), cancel = true) { amountPromptItem = null },
                DialogButton(tr("Registrar")) {
                    val amount = RecurringAmountParser.parse(customAmountText)
                    amountPromptItem = null
                    if (amount != null) userId?.let { uid -> scope.launch { model.confirmRecurring(item, uid, amount) } }
                },
            ),
            onDismissRequest = { amountPromptItem = null },
            textField = customAmountText to { customAmountText = it },
            placeholder = tr("Monto, ej. %@", AppCountry.current.amountExample),
        )
    }
    otherAmountSuggestion?.let { suggestion ->
        DashboardAlert(
            title = tr("¿Cuánto pagaste de %@?", suggestion.name),
            message = tr("Lo anotamos este mes y lo guardamos como gasto fijo para recordártelo."),
            buttons = listOf(
                DialogButton(tr("Cancelar"), cancel = true) { otherAmountSuggestion = null },
                DialogButton(tr("Registrar")) {
                    val amount = RecurringAmountParser.parse(suggestionAmountText)
                    otherAmountSuggestion = null
                    if (amount != null) userId?.let { uid -> scope.launch { model.acceptSuggestion(suggestion, uid, amount) } }
                },
            ),
            onDismissRequest = { otherAmountSuggestion = null },
            textField = suggestionAmountText to { suggestionAmountText = it },
            placeholder = tr("Monto, ej. %@", AppCountry.current.amountExample),
        )
    }
    if (choosingPrimary) {
        ActionSheet(
            title = tr("Elige tu cuenta principal"),
            message = null,
            actions = model.accounts.filter { it.type != AccountType.LOAN }.map { account ->
                DialogButton(account.name) { choosingPrimary = false; scope.launch { model.setPrimary(account.id) } }
            },
            onDismissRequest = { choosingPrimary = false },
        )
    }
    missionError?.let { message ->
        DashboardAlert(tr("Algo salió mal"), message, listOf(DialogButton("OK") { missionError = null }), { missionError = null })
    }
    model.errorMessage?.let { message ->
        DashboardAlert(tr("Algo salió mal"), message, listOf(DialogButton("OK") { model.errorMessage = null }), { model.errorMessage = null })
    }
}

/** El cuaderno del día sin estado propio (para la pantalla y las capturas). */
@Composable
internal fun DayJournalContent(model: DayJournalModel, ui: HoyUiState, actions: HoyActions) {
    val colors = MonAviTheme.colors
    val showToday = model.isViewingToday && !ui.isSearching
    Box(Modifier.fillMaxSize().background(colors.systemBackground).statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            HoyToolbar(model, actions)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                HoyHeader(model, actions)
                if (ui.isSearching) SearchField(model, actions)
                if (ui.showCancellation) CancellationBanner(ui.cancellationEndsAt, actions.onCancellation)
                TotalsCard(model.todayNet, model.todayIncome, model.todayExpense, model.totalOverBudget)

                val alert = model.debtAlert
                if (alert != null && showToday) DebtAlertBanner(alert, actions.onOpenHealth) { model.dismissDebtAlert(alert) }

                if (showToday) MoneyGuardRows(model, ui, actions)

                val mission = model.welcomeMission
                if (mission != null && mission.isVisible && !model.flag(DashboardKeys.HIDE_WELCOME_MISSION) && showToday) {
                    WelcomeMissionCard(
                        status = mission,
                        isClaiming = ui.isClaimingMission,
                        onAddExpense = actions.onQuickAdd,
                        onScanInvoice = actions.onScanInvoice,
                        onAddBudget = actions.onAddBudget,
                        onClaim = actions.onClaimMission,
                        onHide = { model.setFlag(DashboardKeys.HIDE_WELCOME_MISSION, true) },
                    )
                }

                if (model.accounts.isNotEmpty() && !ui.isSearching) {
                    AccountsStrip(model.accounts, PrimaryAccount.id.takeIf { model.prefsRevision >= 0 }, model::availableCredit, actions.onSeeAllAccounts, actions.onOpenAccount)
                }

                if (!model.flag(DashboardKeys.HIDE_SAVINGS_CARD) && !ui.isSearching) {
                    SavingsCard(model.savingsGoals, model.totalSaved, actions.onOpenSavings) { model.setFlag(DashboardKeys.HIDE_SAVINGS_CARD, true) }
                }

                val level = model.healthLevel
                if (level != null && showToday && alert == null && !model.isHealthLevelHidden) HealthLevelRow(level, actions.onOpenHealth, model::dismissHealthLevel)

                if (model.budgets.isNotEmpty() && !ui.isSearching) {
                    BudgetsSection(model.budgets) { actions.onSelectBudget(it.budget.id) }
                } else if (ui.didLoadBudgets && !model.flag(DashboardKeys.HIDE_BUDGET_INVITE) && showToday) {
                    EmptyBudgetsCard(actions.onAddBudget) { model.setFlag(DashboardKeys.HIDE_BUDGET_INVITE, true) }
                }

                // Avisos del banco que esperan confirmación (features/bankalerts).
                if (showToday) DetectedMovementsTodayCard(model.accounts) { uid -> model.refresh(uid) }

                if (showToday) {
                    val now = Instant.now()
                    model.upcomingCards.forEach { item -> CardDueRow(item, now) { actions.onPayCard(item.debt.id) } }
                    model.savingsDue.forEach { account ->
                        SavingsAvailableRow(account, { actions.onTransferSavings(account) }, { actions.onSnoozeSavings(account) })
                    }
                    model.suggestions.filter { "s-${it.id}" !in ui.hiddenForNow }.forEach { suggestion ->
                        SuggestionCard(
                            suggestion,
                            onAccept = { amount -> actions.onAcceptSuggestion(suggestion, amount) },
                            onOtherAmount = { actions.onOtherSuggestionAmount(suggestion) },
                            onDismiss = { actions.onDismissSuggestion(suggestion) },
                            onHide = { ui.hide("s-${suggestion.id}") },
                        )
                    }
                }

                if (model.pendingBills.isNotEmpty()) BillsStrip(model.pendingBills, actions.onOpenBills)

                model.dueToday.filter { "r-${it.id}" !in ui.hiddenForNow }.forEach { item ->
                    RecurringReminderRow(
                        item,
                        onConfirm = { actions.onConfirmRecurring(item) },
                        onOtherAmount = { actions.onOtherRecurringAmount(item) },
                        onNotYet = { model.dismissReminder(item) },
                        onHide = { ui.hide("r-${item.id}") },
                    )
                }

                TransactionList(model, ui, actions)
            }
        }
        FabRow(actions, Modifier.align(Alignment.BottomCenter))
    }
}

/** Barra de arriba: regalo (Canjear premios) y "Cerrar el día". */
@Composable
private fun HoyToolbar(model: DayJournalModel, actions: HoyActions) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            GlassCircleButton(
                Icons.Filled.CardGiftcard,
                if (model.activeGiftsCount > 0) tr("Canjear premios. Tienes regalos sin usar") else tr("Canjear premios"),
                actions.onGift,
                tint = MonAviBrand.primary,
            )
            if (model.activeGiftsCount > 0) {
                Box(Modifier.align(Alignment.TopEnd).offset(x = (-6).dp, y = 8.dp).size(9.dp).background(MonAviBrand.alert, CircleShape))
            }
        }
        Spacer(Modifier.weight(1f))
        if (model.isViewingToday) {
            if (model.isClosingDay) {
                IosActivityIndicator()
            } else {
                GlassTextButton(tr("Cerrar el día"), actions.onCloseDay, enabled = model.transactions.isNotEmpty())
            }
        }
    }
}

@Composable
private fun HoyHeader(model: DayJournalModel, actions: HoyActions) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (model.isViewingToday) tr("Hoy") else abbreviatedDate(model.selectedDate),
                style = type.title2.rounded().weight(FontWeight.Bold),
                color = colors.label,
            )
            if (!model.isViewingToday) {
                Text(tr("Volver a hoy"), style = type.caption, color = MonAviBrand.primary, modifier = Modifier.clickable(onClick = actions.onBackToToday))
            }
        }
        HeaderCircle(Icons.Filled.CalendarMonth, tr("Ver otro día"), actions.onPickDate)
        HeaderCircle(Icons.Filled.Settings, tr("Ajustes"), actions.onSettings)
    }
}

@Composable
private fun HeaderCircle(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .background(MonAviTheme.colors.secondarySystemBackground, CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(19.dp), tint = MonAviTheme.colors.label)
    }
}

@Composable
private fun SearchField(model: DayJournalModel, actions: HoyActions) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Row(
        Modifier.fillMaxWidth().background(colors.secondarySystemBackground, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.Search, null, Modifier.size(18.dp), tint = colors.secondaryLabel)
        Box(Modifier.weight(1f)) {
            if (model.searchQuery.isEmpty()) Text(tr("Buscar o #etiqueta"), style = type.body, color = colors.tertiaryLabel)
            BasicTextField(
                value = model.searchQuery,
                onValueChange = { model.searchQuery = it },
                singleLine = true,
                textStyle = type.body.copy(color = colors.label),
                cursorBrush = SolidColor(MonAviBrand.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (model.isSearchLoading) {
            IosActivityIndicator(size = 16.dp)
        } else if (model.searchQuery.isNotEmpty()) {
            Icon(Icons.Filled.Cancel, tr("Borrar"), Modifier.size(18.dp).clickable(onClick = actions.onClearSearch), tint = colors.secondaryLabel)
        }
    }
}

@Composable
private fun MoneyGuardRows(model: DayJournalModel, ui: HoyUiState, actions: HoyActions) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        model.primaryPromptAccount?.let { suggested ->
            PrimaryAccountPrompt(suggested, { actions.onConfirmPrimary(suggested) }, actions.onChoosePrimary, model::dismissPrimaryPrompt)
        }
        val income = model.incomeStatus
        if (income != null && "g-income" !in ui.hiddenForNow) {
            if (income.inReview) {
                IncomeNotice("🛡️", tr("Tu cashback está en revisión"), tr("Lo nuevo queda pendiente mientras revisamos."), null, {}, { ui.hide("g-income") })
            } else if (income.shouldOfferVerification()) {
                IncomeNotice("✅", tr("Verifica tus ingresos"), tr("Así cuentan completos en tu cashback."), tr("Verificar ahora"), actions.onVerifyIncome) { ui.hide("g-income") }
            }
        }
        model.visibleWarnings().forEach { warning ->
            MoneyGuardRow(warning, actions.onGuardAction) { model.dismissGuard(warning) }
        }
    }
}

@Composable
private fun TransactionList(model: DayJournalModel, ui: HoyUiState, actions: HoyActions) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val results = model.searchResults
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (ui.isSearching && results != null) {
            Text(tr("%lld resultado(s)", results.size), style = type.caption, color = colors.secondaryLabel)
            if (results.isEmpty() && !model.isSearchLoading) {
                Text(tr("Nada por ahí."), style = type.body, color = colors.secondaryLabel, modifier = Modifier.padding(vertical = 8.dp))
            } else {
                results.forEach { JournalSwipeRow(it, model.pointsByTransaction[it.id], actions) }
            }
        } else if (model.transactions.isEmpty() && !model.isLoading) {
            Text(
                if (model.isViewingToday) tr("Todavía no has anotado nada hoy. Toca el + para empezar.") else tr("No hay movimientos ese día."),
                style = type.body,
                color = colors.secondaryLabel,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            model.transactions.forEach { JournalSwipeRow(it, model.pointsByTransaction[it.id], actions) }
        }
    }
}

/** Deslizar a la izquierda = eliminar; a la derecha = editar. Tocar también edita. */
@Composable
private fun JournalSwipeRow(transaction: FinanceTransaction, points: Int?, actions: HoyActions) {
    SwipeActionsRow(onEdit = { actions.onEdit(transaction) }, onDelete = { actions.onDelete(transaction) }) {
        JournalRow(transaction, points, Modifier.clickable { actions.onEdit(transaction) })
    }
    HorizontalDivider(color = MonAviTheme.colors.separator, thickness = 0.5.dp)
}

/** Accesos rápidos de abajo: +, buscar, escanear y el micrófono grande. */
@Composable
private fun FabRow(actions: HoyActions, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box {
                SmallFab(Icons.Filled.Add, tr("Anotar movimiento"), actions.onQuickAdd, onLongClick = { menu = true }, iconSize = 22)
                // contextMenu de iOS: mantener presionado el +.
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("Pago de deuda")) },
                        leadingIcon = { Icon(Icons.Filled.CreditCard, null) },
                        onClick = { menu = false; actions.onDebtPayment() },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Aportar a meta")) },
                        leadingIcon = { Icon(Icons.Filled.TrackChanges, null) },
                        onClick = { menu = false; actions.onSavingsContribution() },
                    )
                }
            }
            SmallFab(Icons.Filled.Search, tr("Buscar"), actions.onSearch)
            SmallFab(Icons.Filled.QrCodeScanner, tr("Escanear factura"), actions.onScanInvoice)
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(62.dp)
                .shadow(10.dp, CircleShape, ambientColor = MonAviBrand.primary.copy(alpha = 0.4f), spotColor = MonAviBrand.primary.copy(alpha = 0.4f))
                .background(MonAviBrand.headerGradient, CircleShape)
                .clickable(onClick = actions.onVoice)
                .semantics { contentDescription = tr("Anotar movimiento por voz") },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Mic, null, Modifier.size(26.dp), tint = Color.White)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SmallFab(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, iconSize: Int = 20) {
    Box(
        Modifier
            .size(50.dp)
            .shadow(8.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.08f), spotColor = Color.Black.copy(alpha = 0.08f))
            .background(MonAviTheme.colors.systemBackground, CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(iconSize.dp), tint = MonAviTheme.colors.label)
    }
}

/** "¿Cuándo estará libre?": fecha en que el dinero de ahorros queda disponible. */
@Composable
private fun SnoozeSheet(account: Account, onSave: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    var date by remember { mutableStateOf(LocalDate.now().plusDays(7)) }
    IosSheet(onDismissRequest = onDismiss) {
        SheetNavBar(
            tr("¿Cuándo estará libre?"),
            leading = { GlassTextButton(tr("Cancelar"), onDismiss) },
            trailing = { GlassTextButton(tr("Guardar"), { onSave(date) }, prominent = true) },
        )
        Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 32.dp)) {
            SettingsSection(footer = tr("Ese día te volvemos a preguntar si ya está disponible el dinero de %@.", account.name)) {
                DatePickerRow(tr("Disponible desde"), date, { date = it }, minDate = LocalDate.now())
            }
        }
    }
}
