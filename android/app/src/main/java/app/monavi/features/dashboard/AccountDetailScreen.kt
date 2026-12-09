package app.monavi.features.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.monavi.core.CardPaymentTracker
import app.monavi.core.CategoryDisplay
import app.monavi.core.CreditCardSchedule
import app.monavi.core.PrimaryAccount
import app.monavi.core.RecurringAmountParser
import app.monavi.core.i18n.tr
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.SavingsAvailability
import app.monavi.features.settings.ButtonRow
import app.monavi.features.settings.ErrorAlert
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.LabeledRow
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.settings.SettingsPage
import app.monavi.features.settings.SettingsSection
import app.monavi.features.settings.SheetNavBar
import app.monavi.features.settings.TextRow
import app.monavi.features.settings.ToggleRow
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.ListRow
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

private const val HISTORY_LIMIT = 50
private val editableTypes = listOf(AccountType.CHECKING, AccountType.SAVINGS, AccountType.CASH, AccountType.INVESTMENT, AccountType.OTHER)

/** Texto de "¿Eliminar X?" (deleteMessage de iOS). */
internal fun deleteAccountMessage(account: Account, movementCount: Long): String {
    val parts = mutableListOf<String>()
    if (movementCount > 0) {
        parts += if (movementCount == 1L) tr("Tiene 1 movimiento. Puedes pasarlo a otra cuenta para no perder tu historial (el saldo de esa cuenta no cambia).")
        else tr("Tiene %@ movimientos. Puedes pasarlos a otra cuenta para no perder tu historial (el saldo de esa cuenta no cambia).", movementCount.toString())
    }
    if (!account.type.isLiability && account.balance.signum() != 0) {
        parts += tr("Su saldo deja de contarse; si ese dinero sigue existiendo, pásalo antes con «Pasar a otra cuenta».")
    }
    parts += tr("Esto no se puede deshacer.")
    return parts.joinToString(" ")
}

/**
 * Detalle de una cuenta (AccountDetailView, en AccountTransferView.swift): principal, tipo,
 * saldo, nombre, bloqueo, pasar a otra cuenta, historial y eliminar.
 */
@Composable
fun AccountDetailEntry(
    account: Account,
    onBack: () -> Unit,
    onChanged: () -> Unit = {},
    backend: DashboardBackend = RepositoryDashboardBackend,
) {
    val userId = currentUserId()
    val scope = rememberCoroutineScope()
    val state = remember(account.id) { AccountDetailState(account) }
    var transferring by remember { mutableStateOf(false) }
    LaunchedEffect(account.id) {
        state.history = runCatching { backend.transactionsByAccount(account.id, HISTORY_LIMIT.toLong()) }.getOrDefault(emptyList())
        state.isLoadingHistory = false
        state.movementCount = runCatching { backend.countByAccount(account.id) }.getOrDefault(0)
        userId?.let { uid -> state.others = runCatching { backend.accounts(uid) }.getOrDefault(emptyList()).filter { it.id != account.id } }
    }
    AccountDetailContent(
        state = state,
        onBack = onBack,
        actions = AccountDetailActions(
            markPrimary = {
                scope.launch {
                    state.isSavingPrimary = true
                    runCatching { backend.setPrimaryAccount(account.id) }
                        .onSuccess { PrimaryAccount.cache(account.id); state.isPrimary = true; state.primaryMessage = null }
                        .onFailure { state.primaryMessage = tr("No se pudo marcar como principal. Revisa tu conexión e inténtalo de nuevo.") }
                    state.isSavingPrimary = false
                }
            },
            changeType = { type ->
                scope.launch {
                    runCatching { backend.updateAccountType(account.id, type) }
                        .onSuccess {
                            state.type = type
                            state.typeMessage = if (type.isReserve) tr("Listo. Como es dinero apartado, no se suma a lo que tienes para gastar.") else tr("Listo: tipo actualizado.")
                            onChanged()
                        }
                        .onFailure { state.typeMessage = tr("No se pudo cambiar el tipo: %@", it.localizedMessage) }
                }
            },
            saveBalance = {
                val entered = RecurringAmountParser.parse(state.balanceText) ?: return@AccountDetailActions
                scope.launch {
                    state.isSaving = true
                    runCatching { backend.saveBalance(entered, account) }
                        .onSuccess { state.shownAmount = entered; state.isEditingBalance = false; state.balanceMessage = tr("Listo: saldo actualizado."); onChanged() }
                        .onFailure { state.balanceMessage = tr("No se pudo guardar: %@", it.localizedMessage) }
                    state.isSaving = false
                }
            },
            rename = {
                val trimmed = state.renameText.trim().take(80)
                if (trimmed.isNotEmpty()) scope.launch {
                    runCatching { backend.renameAccount(account.id, trimmed) }
                        .onSuccess { state.name = trimmed; onChanged() }
                        .onFailure { state.actionMessage = tr("No se pudo cambiar el nombre: %@", it.localizedMessage) }
                }
            },
            saveAvailability = {
                scope.launch {
                    state.isSaving = true
                    val date = if (state.isLocked) state.availableOn else null
                    runCatching { backend.setAvailableOn(date, account.id) }
                        .onSuccess {
                            state.availabilityMessage = if (date != null) tr("Listo: el %@ te preguntamos si ya está disponible.", SavingsAvailability.label(SavingsAvailability.string(date)))
                            else tr("Listo: sin bloqueo, el dinero siempre está disponible.")
                            onChanged()
                        }
                        .onFailure { state.availabilityMessage = tr("No se pudo guardar: %@", it.localizedMessage) }
                    state.isSaving = false
                }
            },
            transfer = { transferring = true },
            delete = { moveTo ->
                scope.launch {
                    state.isDeleting = true
                    runCatching { backend.deleteAccount(account.id, moveTo) }
                        .onSuccess { onChanged(); onBack() }
                        .onFailure { state.actionMessage = tr("No se pudo eliminar: %@", it.localizedMessage) }
                    state.isDeleting = false
                }
            },
        ),
    )
    if (transferring && userId != null) {
        AccountTransferSheet(userId, backend, preselectedSourceId = account.id, onDone = onChanged, onDismiss = { transferring = false })
    }
}

class AccountDetailState(val account: Account) {
    var name by mutableStateOf(account.name)
    var type by mutableStateOf(account.type)
    var shownAmount by mutableStateOf<BigDecimal?>(null)
    var isPrimary by mutableStateOf(PrimaryAccount.id == account.id)
    var isSavingPrimary by mutableStateOf(false)
    var primaryMessage by mutableStateOf<String?>(null)
    var typeMessage by mutableStateOf<String?>(null)
    var isEditingBalance by mutableStateOf(false)
    var balanceText by mutableStateOf("")
    var balanceMessage by mutableStateOf<String?>(null)
    var isSaving by mutableStateOf(false)
    var renameText by mutableStateOf("")
    var isRenaming by mutableStateOf(false)
    var isLocked by mutableStateOf(SavingsAvailability.date(account.availableOn) != null)
    var availableOn by mutableStateOf(SavingsAvailability.date(account.availableOn) ?: SavingsAvailability.suggestedDate())
    var availabilityMessage by mutableStateOf<String?>(null)
    var history by mutableStateOf<List<FinanceTransaction>>(emptyList())
    var isLoadingHistory by mutableStateOf(true)
    var movementCount by mutableStateOf(0L)
    var others by mutableStateOf<List<Account>>(emptyList())
    var isDeleting by mutableStateOf(false)
    var actionMessage by mutableStateOf<String?>(null)
    var showingDeleteOptions by mutableStateOf(false)
    var showingLastAccountNotice by mutableStateOf(false)
}

class AccountDetailActions(
    val markPrimary: () -> Unit = {},
    val changeType: (AccountType) -> Unit = {},
    val saveBalance: () -> Unit = {},
    val rename: () -> Unit = {},
    val saveAvailability: () -> Unit = {},
    val transfer: () -> Unit = {},
    val delete: (String?) -> Unit = {},
)

@Composable
internal fun AccountDetailContent(state: AccountDetailState, onBack: (() -> Unit)?, actions: AccountDetailActions) {
    val account = state.account
    val colors = MonAviTheme.colors
    SettingsPage(state.name, onBack = onBack, large = false) {
        if (account.type != AccountType.LOAN) {
            SettingsSection(footer = tr("La cuenta principal es la que más usas: ahí se anota lo que dices por voz, lo de Anotar rápido y los atajos, y de ahí sale el pago de tus tarjetas, a menos que elijas otra.")) {
                if (state.isPrimary) {
                    ListRow(tr("Es tu cuenta principal"), icon = Icons.Filled.Star, titleColor = MonAviBrand.primary)
                } else {
                    ButtonRow(if (state.isSavingPrimary) tr("Guardando…") else tr("Marcar como principal"), actions.markPrimary, icon = Icons.Filled.StarBorder, enabled = !state.isSavingPrimary)
                }
                state.primaryMessage?.let { TextRow(it, color = MonAviBrand.alert, small = true) }
            }
        }
        SettingsSection(
            footer = if (account.type == AccountType.CREDIT_CARD) tr("Escribe lo que debes según tu banco. No se anota como gasto ni como pago.")
            else tr("Escribe el saldo que ves en tu banco. No se anota como gasto ni como ingreso."),
        ) {
            if (account.type.isLiability) {
                LabeledRow(tr("Tipo"), account.type.label)
            } else {
                MenuPickerRow(tr("Tipo"), state.type, editableTypes, { it.label }, actions.changeType)
                state.typeMessage?.let { TextRow(it, color = colors.secondaryLabel, small = true) }
            }
            RowSeparator()
            LabeledRow(if (account.type == AccountType.CREDIT_CARD) tr("Debes") else tr("Saldo"), money(state.shownAmount ?: account.displayAmount))
            RowSeparator()
            if (state.isEditingBalance) {
                FormTextField(if (account.type == AccountType.CREDIT_CARD) tr("Lo que debes hoy") else tr("Saldo de hoy"), state.balanceText, { state.balanceText = it }, KeyboardType.Decimal, prefix = "$")
                RowSeparator()
                ButtonRow(if (state.isSaving) tr("Guardando…") else tr("Guardar saldo"), actions.saveBalance, enabled = !state.isSaving && RecurringAmountParser.parse(state.balanceText) != null)
            } else {
                ButtonRow(tr("Ajustar saldo"), {
                    state.balanceText = (state.shownAmount ?: account.displayAmount).stripTrailingZeros().toPlainString()
                    state.balanceMessage = null
                    state.isEditingBalance = true
                }, icon = Icons.Filled.Edit)
            }
            state.balanceMessage?.let { TextRow(it, color = colors.secondaryLabel, small = true) }
            RowSeparator()
            ButtonRow(tr("Cambiar nombre"), { state.renameText = state.name; state.isRenaming = true }, icon = Icons.Filled.TextFields)
        }
        if (!account.type.isLiability) {
            SettingsSection(
                header = tr("¿Cuándo está disponible?"),
                footer = tr("Para plazos fijos o ahorros que se liberan en una fecha (ej. diciembre). Ese día te preguntamos si ya está disponible y te ayudamos a pasarlo a otra cuenta. Si no tiene bloqueo, el dinero siempre está disponible."),
            ) {
                ToggleRow(tr("El dinero está bloqueado hasta una fecha"), state.isLocked, { state.isLocked = it })
                if (state.isLocked) {
                    RowSeparator()
                    DatePickerRow(tr("Disponible desde"), state.availableOn, { state.availableOn = it }, minDate = LocalDate.now())
                }
                RowSeparator()
                ButtonRow(if (state.isSaving) tr("Guardando…") else tr("Guardar"), actions.saveAvailability, enabled = !state.isSaving)
                state.availabilityMessage?.let { TextRow(it, color = colors.secondaryLabel, small = true) }
            }
            SettingsSection {
                ButtonRow(tr("Pasar a otra cuenta"), actions.transfer, icon = Icons.AutoMirrored.Filled.CompareArrows, enabled = account.balance.signum() > 0)
            }
        }
        SettingsSection(header = tr("Movimientos"), footer = if (state.history.size >= HISTORY_LIMIT) tr("Se muestran los últimos %lld.", HISTORY_LIMIT) else null) {
            when {
                state.isLoadingHistory -> Box(Modifier.fillMaxWidth().padding(14.dp)) { IosActivityIndicator() }
                state.history.isEmpty() -> TextRow(tr("Todavía no hay movimientos en esta cuenta."), color = colors.secondaryLabel)
                else -> state.history.forEachIndexed { i, t ->
                    if (i > 0) RowSeparator()
                    HistoryRow(t)
                }
            }
        }
        SettingsSection {
            ButtonRow(
                if (state.isDeleting) tr("Eliminando…") else tr("Eliminar esta cuenta"),
                { if (state.others.isEmpty()) state.showingLastAccountNotice = true else state.showingDeleteOptions = true },
                icon = Icons.Filled.Delete,
                destructive = true,
                enabled = !state.isDeleting,
            )
            state.actionMessage?.let { TextRow(it, color = colors.secondaryLabel, small = true) }
        }
    }
    if (state.isRenaming) {
        DashboardAlert(
            tr("Cambiar nombre"),
            tr("Ponle el nombre que quieras, ej. \"Ahorro viaje\"."),
            listOf(
                DialogButton(tr("Guardar")) { state.isRenaming = false; actions.rename() },
                DialogButton(tr("Cancelar"), cancel = true) { state.isRenaming = false },
            ),
            onDismissRequest = { state.isRenaming = false },
            textField = state.renameText to { v: String -> state.renameText = v },
            placeholder = tr("Nombre de la cuenta"),
            keyboardType = KeyboardType.Text,
        )
    }
    if (state.showingLastAccountNotice) {
        DashboardAlert(
            tr("No se puede eliminar"),
            tr("Necesitas al menos una cuenta en MonAvi. Crea otra antes de eliminar esta."),
            listOf(DialogButton("OK", cancel = true) { state.showingLastAccountNotice = false }),
            onDismissRequest = { state.showingLastAccountNotice = false },
        )
    }
    if (state.showingDeleteOptions) {
        val close = { state.showingDeleteOptions = false }
        val moves = if (state.movementCount > 0) state.others.take(4).map { other ->
            DialogButton(tr("Pasar movimientos a %@ y eliminar", other.name)) { close(); actions.delete(other.id) }
        } else emptyList()
        ActionSheet(
            tr("¿Eliminar %@?", state.name),
            deleteAccountMessage(account, state.movementCount),
            moves + DialogButton(if (state.movementCount > 0) tr("Eliminar con sus movimientos") else tr("Eliminar"), destructive = true) { close(); actions.delete(null) },
            onDismissRequest = close,
        )
    }
}

@Composable
private fun HistoryRow(transaction: FinanceTransaction) {
    val colors = MonAviTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(CategoryDisplay.emoji(transaction.category) ?: transaction.movementType.emoji, style = MonAviTheme.type.body)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                transaction.description ?: CategoryDisplay.name(transaction.category)?.let { CategoryDisplay.label(it) } ?: transaction.movementType.displayName,
                style = MonAviTheme.type.body, color = colors.label, maxLines = 1,
            )
            Text("${abbreviatedDate(transaction.occurredAt)}, ${shortTime(transaction.occurredAt)}", style = MonAviTheme.type.caption, color = colors.secondaryLabel)
        }
        Text(money(transaction.amount), style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = transaction.movementType.tint)
    }
}

// ---- Pasar a otra cuenta (AccountTransferView.swift)

internal object TransferDefaults {
    fun source(accounts: List<Account>, preselected: String?): Account? {
        val sources = accounts.filter { !it.type.isLiability }
        return sources.firstOrNull { it.id == preselected } ?: sources.firstOrNull { it.type.isReserve } ?: sources.firstOrNull()
    }

    fun destination(accounts: List<Account>, source: Account?): Account? =
        accounts.firstOrNull { it.id != source?.id && !it.type.isReserve && !it.type.isLiability } ?: accounts.firstOrNull { it.id != source?.id }

    fun footer(source: Account?, destination: Account?, amount: BigDecimal): String {
        if (source == null || destination == null || amount.signum() <= 0) return tr("Es dinero tuyo que cambia de cuenta: no cuenta como gasto ni como ingreso.")
        val left = source.balance - amount
        return if (left.signum() <= 0) tr("%@ queda en \$0 y %@ sube %@.", source.name, destination.name, money(amount))
        else tr("%@ queda en %@ y %@ sube %@.", source.name, money(left), destination.name, money(amount))
    }
}

@Composable
internal fun AccountTransferSheet(
    userId: String,
    backend: DashboardBackend,
    preselectedSourceId: String?,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
    initialAccounts: List<Account> = emptyList(),
) {
    var accounts by remember { mutableStateOf(initialAccounts) }
    var fromId by remember { mutableStateOf<String?>(null) }
    var toId by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        if (accounts.isEmpty()) accounts = runCatching { backend.accounts(userId) }.getOrDefault(emptyList())
        val source = TransferDefaults.source(accounts, preselectedSourceId)
        fromId = source?.id
        toId = TransferDefaults.destination(accounts, source)?.id
        // Si el ahorro ya se liberó, se propone pasarlo completo.
        if (source != null && SavingsAvailability.isDue(source) && source.balance.signum() > 0) amountText = source.balance.stripTrailingZeros().toPlainString()
    }
    val source = accounts.firstOrNull { it.id == fromId }
    val destination = accounts.firstOrNull { it.id == toId }
    val amount = RecurringAmountParser.parse(amountText) ?: BigDecimal.ZERO
    val canSave = !isSaving && amount.signum() > 0 && source != null && destination != null && amount <= source.balance

    IosSheet(onDismissRequest = onDismiss) {
        SheetNavBar(
            tr("Pasar a otra cuenta"),
            leading = { GlassTextButton(tr("Cancelar"), onDismiss) },
            trailing = {
                GlassTextButton(tr("Pasar"), {
                    if (source != null && destination != null) scope.launch {
                        isSaving = true
                        runCatching { backend.transfer(amount, source, destination, userId) }
                            .onSuccess { onDone(); onDismiss() }
                            .onFailure { errorMessage = tr("No se pudo hacer la transferencia: %@", it.localizedMessage) }
                        isSaving = false
                    }
                }, enabled = canSave, prominent = true)
            },
        )
        TransferForm(accounts, source, destination, { fromId = it.id; if (toId == it.id) toId = TransferDefaults.destination(accounts, it)?.id }, { toId = it.id }, amountText, { amountText = it }, amount, errorMessage)
    }
}

@Composable
internal fun TransferForm(
    accounts: List<Account>,
    source: Account?,
    destination: Account?,
    onSource: (Account) -> Unit,
    onDestination: (Account) -> Unit,
    amountText: String,
    onAmount: (String) -> Unit,
    amount: BigDecimal,
    errorMessage: String?,
) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).formScroll(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SettingsSection {
            MenuPickerRow(tr("Desde"), source, accounts.filter { !it.type.isLiability }, { it?.let { a -> "${a.name} · ${money(a.balance)}" } ?: "" }, { it?.let(onSource) })
            RowSeparator()
            MenuPickerRow(tr("Hacia"), destination, accounts.filter { it.id != source?.id }, { a ->
                a?.let { if (it.type == AccountType.CREDIT_CARD) tr("%@ (abono a la tarjeta)", it.name) else it.name } ?: ""
            }, { it?.let(onDestination) })
            if (source != null && SavingsAvailability.isLocked(source)) {
                SavingsAvailability.label(source.availableOn)?.let {
                    TextRow(tr("Ojo: marcaste que este dinero está bloqueado hasta el %@.", it), color = MonAviTheme.colors.systemOrange, caption = true)
                }
            }
        }
        SettingsSection(footer = TransferDefaults.footer(source, destination, amount)) {
            FormTextField(tr("¿Cuánto pasas?"), amountText, onAmount, KeyboardType.Decimal, prefix = "$")
            if (source != null && source.balance.signum() > 0) {
                RowSeparator()
                ButtonRow(tr("Pasar todo (%@)", money(source.balance)), { onAmount(source.balance.stripTrailingZeros().toPlainString()) })
            }
        }
        if (source != null && amount > source.balance) {
            SettingsSection { TextRow(tr("Es más de lo que tiene %@.", source.name), color = MonAviBrand.alert) }
        }
        if (errorMessage != null) SettingsSection { TextRow(errorMessage, color = MonAviBrand.alert) }
    }
}

// ---- Pagar tarjeta / Pago de deuda (QuickDebtPaymentView.swift)

@Composable
internal fun CardPaymentSheet(
    userId: String,
    backend: DashboardBackend,
    preselectedDebtId: String?,
    prefilledAmount: BigDecimal? = null,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
    initialDebts: List<Debt>? = null,
    initialAccounts: List<Account> = emptyList(),
) {
    var debts by remember { mutableStateOf(initialDebts ?: emptyList()) }
    var accounts by remember { mutableStateOf(initialAccounts) }
    var isLoading by remember { mutableStateOf(initialDebts == null) }
    var debtId by remember { mutableStateOf(preselectedDebtId) }
    var accountId by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf(prefilledAmount?.stripTrailingZeros()?.toPlainString() ?: "") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        if (initialDebts == null) debts = runCatching { backend.debts(userId) }.getOrDefault(emptyList())
        if (accounts.isEmpty()) accounts = runCatching { backend.accounts(userId) }.getOrDefault(emptyList())
        isLoading = false
        val active = debts.filter { it.status != DebtStatus.PAID_OFF }
        if (debtId == null || active.none { it.id == debtId }) debtId = active.firstOrNull()?.id
        accountId = PrimaryAccount.defaultAccount(accounts.filter { !it.type.isLiability })?.id
    }
    val active = debts.filter { it.status != DebtStatus.PAID_OFF }
    val debt = active.firstOrNull { it.id == debtId }
    val amount = RecurringAmountParser.parse(amountText) ?: BigDecimal.ZERO
    IosSheet(onDismissRequest = onDismiss) {
        FittedSheetNavBar(
            if (debt?.isCard == true) tr("Pagar tarjeta") else tr("Pago de deuda"),
            leading = { GlassTextButton(tr("Cancelar"), onDismiss) },
            trailing = {
                GlassTextButton(tr("Registrar pago"), {
                    val d = debt ?: return@GlassTextButton
                    val acc = accountId ?: return@GlassTextButton
                    scope.launch {
                        isSaving = true
                        runCatching { backend.payDebt(d.id, amount.min(d.balance), acc, d.creditor, userId) }
                            .onSuccess {
                                d.paymentDay?.let { day -> CreditCardSchedule.nextDueDate(day)?.let { CardPaymentTracker.markPaid(d.id) } }
                                onDone(); onDismiss()
                            }
                            .onFailure { errorMessage = it.localizedMessage ?: it.toString() }
                        isSaving = false
                    }
                }, enabled = !isSaving && debt != null && accountId != null && amount.signum() > 0, prominent = true)
            },
        )
        CardPaymentForm(active, debt, { debtId = it.id }, accounts.filter { !it.type.isLiability }, accountId, { accountId = it }, amountText, { amountText = it }, amount, isLoading, errorMessage)
    }
}

@Composable
internal fun CardPaymentForm(
    debts: List<Debt>,
    debt: Debt?,
    onDebt: (Debt) -> Unit,
    sources: List<Account>,
    accountId: String?,
    onAccount: (String) -> Unit,
    amountText: String,
    onAmount: (String) -> Unit,
    amount: BigDecimal,
    isLoading: Boolean,
    errorMessage: String?,
) {
    val colors = MonAviTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).formScroll(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (debts.isEmpty() && !isLoading) {
            SettingsSection { TextRow(tr("No tienes deudas activas registradas."), color = colors.secondaryLabel) }
            return@Column
        }
        SettingsSection {
            MenuPickerRow(if (debt?.isCard == true) tr("Tarjeta") else tr("Deuda"), debt, debts, { it?.creditor ?: "" }, { it?.let(onDebt) })
            if (debt != null) {
                RowSeparator()
                LabeledRow(tr("Debes"), money(debt.balance))
                val limit = debt.creditLimit
                val available = debt.availableCredit
                if (limit != null && limit.signum() > 0 && available != null) {
                    RowSeparator()
                    LabeledRow(tr("Cupo disponible"), tr("%1\$@ de %2\$@", money(available), money(limit)))
                }
                debt.paymentDay?.let {
                    RowSeparator()
                    LabeledRow(tr("Vence"), tr("el día %@ de cada mes", it.toString()))
                }
            }
        }
        SettingsSection(header = tr("¿Cuánto pagas?")) {
            if (debt != null) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("${tr("Mínimo")} · ${money(debt.estimatedMinimum)}", { onAmount(debt.estimatedMinimum.stripTrailingZeros().toPlainString()) }, style = PillStyle.Bordered)
                    PillButton("${tr("Todo")} · ${money(debt.balance)}", { onAmount(debt.balance.stripTrailingZeros().toPlainString()) }, style = PillStyle.Bordered)
                }
                RowSeparator()
            }
            FormTextField(tr("Monto del pago"), amountText, onAmount, KeyboardType.Decimal, prefix = "$")
            if (debt != null && amount.signum() > 0 && amount < debt.estimatedMinimum) {
                TextRow(tr("Es menos que el mínimo: puede generar recargos e intereses de mora."), color = colors.systemOrange, caption = true)
            }
        }
        SettingsSection(
            header = tr("¿De dónde sale el dinero?"),
            footer = tr("El pago baja de esa cuenta y reduce lo que debes. No cuenta como gasto nuevo: lo que compraste con la tarjeta ya se contó."),
        ) {
            MenuPickerRow(tr("Sale de"), sources.firstOrNull { it.id == accountId }, sources, { it?.let { a -> "${a.name} · ${money(a.balance)}" } ?: "" }, { it?.let { a -> onAccount(a.id) } })
        }
        if (errorMessage != null) SettingsSection { TextRow(errorMessage, color = MonAviBrand.alert) }
    }
}
