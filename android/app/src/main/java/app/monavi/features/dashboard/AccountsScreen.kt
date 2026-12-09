package app.monavi.features.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.AppCountry
import app.monavi.core.CategoryDisplay
import app.monavi.core.CreditCardMath
import app.monavi.core.CreditCardSchedule
import app.monavi.core.InterestPeriod
import app.monavi.core.KeyValueStore
import app.monavi.core.MonAviStores
import app.monavi.core.MoneyFormat
import app.monavi.core.PrimaryAccount
import app.monavi.core.categories.CategoryUsage
import app.monavi.core.i18n.tr
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.InvoiceDateFormat
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewAccount
import app.monavi.data.model.NewDebt
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.SavingsAvailability
import app.monavi.data.model.TransactionCategory
import app.monavi.features.settings.ButtonRow
import app.monavi.features.settings.ErrorAlert
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.settings.SettingsPage
import app.monavi.features.settings.SettingsSection
import app.monavi.features.settings.SheetNavBar
import app.monavi.features.settings.TextRow
import app.monavi.features.settings.ToggleRow
import app.monavi.ui.LocalAppState
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.MovementTypeOption
import app.monavi.ui.components.MovementTypePicker
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** Usuario actual para las pantallas de Hoy (las pruebas lo fijan sin sesión). */
val LocalDashboardUserId = staticCompositionLocalOf<String?> { null }

@Composable
internal fun currentUserId(): String? = LocalDashboardUserId.current ?: LocalAppState.current?.currentUserId

/** Estado de «Cuentas» (DashboardViewModel.swift). */
class AccountsModel(private val backend: DashboardBackend = RepositoryDashboardBackend) {
    var accounts by mutableStateOf<List<Account>>(emptyList())
    var recentTransactions by mutableStateOf<List<FinanceTransaction>>(emptyList())
    var searchResults by mutableStateOf<List<FinanceTransaction>?>(null)
    var errorMessage by mutableStateOf<String?>(null)

    /** Lo que tienes: tarjetas suman su saldo (negativo si debes), préstamos restan. */
    val totalBalance: BigDecimal
        get() = accounts.fold(BigDecimal.ZERO) { acc, a ->
            when (a.type) {
                AccountType.LOAN -> acc - a.balance
                else -> acc + a.balance
            }
        }

    suspend fun refresh(userId: String) {
        try {
            accounts = backend.accounts(userId)
            recentTransactions = backend.fetchRecent(userId, 20)
        } catch (e: Exception) {
            errorMessage = tr("No se pudo cargar tu información: %@", e.localizedMessage ?: e)
        }
    }

    suspend fun search(userId: String, query: String) {
        if (query.trim().isEmpty()) {
            searchResults = null
            return
        }
        try {
            searchResults = backend.search(userId, query.trim())
        } catch (e: Exception) {
            errorMessage = tr("No se pudo buscar: %@", e.localizedMessage ?: e)
        }
    }

    suspend fun addAccount(new: NewAccount) {
        val created = backend.addAccount(new)
        accounts = accounts + created
    }

    suspend fun addTransaction(new: NewTransaction): FinanceTransaction {
        val created = backend.addTransaction(new)
        recentTransactions = (listOf(created) + recentTransactions).take(20)
        accounts = accounts.map { if (it.id == created.accountId) it.copy(balance = it.balance + created.amount) else it }
        return created
    }
}

/** Subtítulo de una cuenta en la lista (accountSubtitle de iOS). */
internal fun accountSubtitle(account: Account, now: Instant = Instant.now()): String {
    if (account.type == AccountType.CREDIT_CARD) return tr("Tarjeta de crédito · %@", account.balanceCaption.lowercase())
    if (SavingsAvailability.isLocked(account, now)) {
        SavingsAvailability.label(account.availableOn)?.let { return tr("%@ · disponible el %@", account.type.label, it) }
    }
    return account.type.label
}

/**
 * «Cuentas» (DashboardView.swift): balance total, cuentas y movimientos recientes, con
 * búsqueda. Ajustes > Cuentas y "Ver todas" de Hoy abren esta pantalla.
 */
@Composable
fun AccountsEntry(onBack: () -> Unit, backend: DashboardBackend = RepositoryDashboardBackend) {
    val context = LocalContext.current
    remember { DashboardStores.install(context) }
    val userId = currentUserId()
    val model = remember { AccountsModel(backend) }
    val scope = rememberCoroutineScope()
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var addingAccount by remember { mutableStateOf(false) }
    var addingTransaction by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(userId) { userId?.let { model.refresh(it) } }
    LaunchedEffect(query) { userId?.let { model.search(it, query) } }

    AnimatedContent(
        targetState = detailId,
        transitionSpec = {
            val spec = tween<androidx.compose.ui.unit.IntOffset>(350)
            if (targetState != null) slideInHorizontally(spec) { it } togetherWith slideOutHorizontally(spec) { -it / 3 }
            else slideInHorizontally(spec) { -it / 3 } togetherWith slideOutHorizontally(spec) { it }
        },
        label = "accounts",
        modifier = Modifier.fillMaxSize(),
    ) { id ->
        val account = id?.let { aid -> model.accounts.firstOrNull { it.id == aid } }
        if (account != null) {
            AccountDetailEntry(account, onBack = { detailId = null }, onChanged = { userId?.let { scope.launch { model.refresh(it) } } }, backend = backend)
        } else {
            AccountsContent(
                model = model,
                query = query,
                onQueryChange = { query = it },
                onBack = onBack,
                onOpen = { detailId = it.id },
                onAddAccount = { addingAccount = true },
                onAddTransaction = { addingTransaction = true },
            )
        }
    }
    if (addingAccount && userId != null) {
        AddAccountSheet(userId, backend, onSaved = { scope.launch { model.refresh(userId) } }, onDismiss = { addingAccount = false })
    }
    if (addingTransaction && userId != null) {
        AddTransactionSheet(model, userId, onDismiss = { addingTransaction = false })
    }
    ErrorAlert(model.errorMessage, onDismiss = { model.errorMessage = null })
}

@Composable
internal fun AccountsContent(
    model: AccountsModel,
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: (() -> Unit)?,
    onOpen: (Account) -> Unit,
    onAddAccount: () -> Unit,
    onAddTransaction: () -> Unit,
) {
    val colors = MonAviTheme.colors
    SettingsPage(tr("Cuentas"), onBack = onBack) {
        SearchBarField(tr("Buscar por texto o #etiqueta"), query, onQueryChange, Modifier.padding(horizontal = 16.dp))
        val results = model.searchResults
        if (results != null) {
            SettingsSection(header = tr("Resultados")) {
                if (results.isEmpty()) TextRow(tr("Sin resultados para \"%@\"", query), color = colors.secondaryLabel)
                results.forEachIndexed { i, t ->
                    if (i > 0 || results.isEmpty()) RowSeparator()
                    AccountsTransactionRow(t)
                }
            }
        } else {
            SettingsSection {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Balance total"), style = MonAviTheme.type.caption, color = colors.secondaryLabel)
                    Text(money(model.totalBalance), style = MonAviTheme.type.largeTitle.copy(fontSize = 34.sp).weight(FontWeight.Bold), color = colors.label)
                }
            }
            SettingsSection(header = tr("Cuentas")) {
                model.accounts.forEach { account ->
                    ListRow(
                        title = account.name,
                        subtitle = accountSubtitle(account),
                        showsChevron = true,
                        onClick = { onOpen(account) },
                        trailing = {
                            Text(
                                money(account.displayAmount),
                                style = MonAviTheme.type.body.weight(FontWeight.Medium),
                                color = if (account.type == AccountType.CREDIT_CARD) colors.systemOrange else colors.label,
                            )
                        },
                    )
                    RowSeparator()
                }
                ButtonRow(tr("Agregar cuenta"), onAddAccount, icon = Icons.Filled.AddCircleOutline)
            }
            SettingsSection(header = tr("Movimientos recientes")) {
                if (model.recentTransactions.isEmpty()) {
                    TextRow(tr("Sin movimientos todavía"), color = colors.secondaryLabel)
                    RowSeparator()
                }
                model.recentTransactions.forEach {
                    AccountsTransactionRow(it)
                    RowSeparator()
                }
                ButtonRow(tr("Agregar movimiento"), onAddTransaction, icon = Icons.Filled.AddCircleOutline, enabled = model.accounts.isNotEmpty())
            }
        }
    }
}

@Composable
private fun AccountsTransactionRow(transaction: FinanceTransaction) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(transaction.movementType.emoji, style = type.body)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(transaction.description ?: transaction.category?.let { CategoryDisplay.label(it) } ?: transaction.movementType.displayName, style = type.body, color = colors.label)
            transaction.category?.let { Text(CategoryDisplay.label(it), style = type.caption, color = colors.secondaryLabel) }
            if (transaction.tags.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    transaction.tags.forEach { tag ->
                        Text(
                            "#$tag",
                            style = type.caption2,
                            color = colors.label,
                            modifier = Modifier.background(colors.tertiarySystemFill, MonAviShapes.capsule).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            val original = transaction.originalAmount
            val currency = transaction.originalCurrency
            if (original != null && currency != null) {
                Text(tr("Originalmente %@ %@", currency, MoneyFormat.usd(original)).replace("USD $", "$"), style = type.caption2, color = colors.secondaryLabel)
            }
        }
        Text(money(transaction.amount), style = type.body, color = transaction.movementType.tint)
    }
}

// ---- Nueva cuenta (AddAccountView.swift + CreditCardFieldsSections)

/** Borrador de los campos de tarjeta (CreditCardFieldsDraft). */
data class CardDraft(
    val limitText: String = "",
    val usedText: String = "",
    val ratePeriod: InterestPeriod = InterestPeriod.ANNUAL,
    val rateText: String = "",
    val minimumText: String = "",
    val hasPaymentDay: Boolean = false,
    val paymentDay: Int = 15,
    val hasStatementDay: Boolean = false,
    val statementDay: Int = 1,
) {
    val limit: BigDecimal? get() = CreditCardMath.parse(limitText)
    val used: BigDecimal? get() = CreditCardMath.parse(usedText)
    val minimum: BigDecimal? get() = CreditCardMath.parse(minimumText)
    val monthlyRate: BigDecimal? get() = CreditCardMath.monthlyRate(rateText, ratePeriod)
}

internal fun canSaveAccount(name: String, type: AccountType, card: CardDraft): Boolean {
    if (name.isEmpty()) return false
    return if (type == AccountType.CREDIT_CARD) (card.limit ?: BigDecimal.ZERO).signum() > 0 && (card.used ?: BigDecimal.ONE.negate()).signum() >= 0 else true
}

@Composable
internal fun AddAccountSheet(userId: String, backend: DashboardBackend, onSaved: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(AccountType.CHECKING) }
    var balanceText by remember { mutableStateOf("") }
    var card by remember { mutableStateOf(CardDraft()) }
    var isLocked by remember { mutableStateOf(false) }
    var availableOn by remember { mutableStateOf(SavingsAvailability.suggestedDate()) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val canSave = canSaveAccount(name, type, card) && !isSaving

    fun save() = scope.launch {
        isSaving = true
        try {
            if (type == AccountType.CREDIT_CARD) {
                val used = card.used ?: return@launch
                val paymentDay = if (card.hasPaymentDay) card.paymentDay else null
                backend.addDebt(
                    NewDebt(
                        userId = userId,
                        creditor = name.trim(),
                        balance = used,
                        creditLimit = card.limit?.takeIf { it.signum() > 0 },
                        interestRateMonthly = card.monthlyRate,
                        minimumPayment = card.minimum,
                        dueDate = paymentDay?.let { CreditCardSchedule.nextDueDate(it) }?.let { InvoiceDateFormat.string(it) },
                        isOverdue = false,
                        paymentDay = paymentDay,
                        statementDay = if (card.hasStatementDay) card.statementDay else null,
                    )
                )
            } else {
                backend.addAccount(
                    NewAccount(
                        userId, name, type, AppCountry.parseAmount(balanceText) ?: BigDecimal.ZERO, AppCountry.current.currencyCode,
                        availableOn = if (type.isReserve && isLocked) SavingsAvailability.string(availableOn) else null,
                    )
                )
            }
            onSaved()
            onDismiss()
        } catch (e: Exception) {
            errorMessage = e.localizedMessage ?: e.toString()
        } finally {
            isSaving = false
        }
    }

    IosSheet(onDismissRequest = onDismiss) {
        SheetNavBar(
            tr("Nueva cuenta"),
            leading = { GlassTextButton(tr("Cancelar"), onDismiss) },
            trailing = { GlassTextButton(tr("Guardar"), { save() }, enabled = canSave, prominent = true) },
        )
        AddAccountForm(
            name, { name = it }, type, { type = it }, balanceText, { balanceText = it }, card, { card = it },
            isLocked, { isLocked = it }, availableOn, { availableOn = it }, errorMessage,
        )
    }
}

@Composable
internal fun AddAccountForm(
    name: String, onName: (String) -> Unit,
    type: AccountType, onType: (AccountType) -> Unit,
    balanceText: String, onBalance: (String) -> Unit,
    card: CardDraft, onCard: (CardDraft) -> Unit,
    isLocked: Boolean, onLocked: (Boolean) -> Unit,
    availableOn: LocalDate, onAvailableOn: (LocalDate) -> Unit,
    errorMessage: String?,
) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp).formScroll(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        SettingsSection {
            FormTextField(if (type == AccountType.CREDIT_CARD) tr("Nombre (ej. Tarjeta del banco)") else tr("Nombre (ej. Cuenta corriente)"), name, onName)
            RowSeparator()
            MenuPickerRow(tr("Tipo"), type, AccountType.entries, { it.label }, onType)
            if (type != AccountType.CREDIT_CARD) {
                RowSeparator()
                FormTextField(tr("Balance actual"), balanceText, onBalance, KeyboardType.Decimal)
            }
            if (type.isReserve) {
                RowSeparator()
                ToggleRow(tr("El dinero está bloqueado hasta una fecha"), isLocked, onLocked)
                if (isLocked) {
                    RowSeparator()
                    DatePickerRow(tr("Disponible desde"), availableOn, onAvailableOn, minDate = LocalDate.now())
                    TextRow(tr("Ese día te preguntamos si ya está disponible y te ayudamos a pasarlo a otra cuenta."), color = MonAviTheme.colors.secondaryLabel, caption = true)
                }
            }
            if (errorMessage != null) {
                RowSeparator()
                TextRow(errorMessage, color = MonAviTheme.colors.systemRed)
            }
        }
        if (type == AccountType.CREDIT_CARD) CreditCardFieldsSections(card, onCard)
    }
}

@Composable
internal fun CreditCardFieldsSections(draft: CardDraft, onChange: (CardDraft) -> Unit, limitIsOptional: Boolean = false) {
    val colors = MonAviTheme.colors
    SettingsSection(header = tr("Cupo"), footer = tr("Lo ideal es usar menos del 30% del cupo.")) {
        LabeledFieldRow(if (limitIsOptional) tr("Cupo (si es tarjeta)") else tr("Cupo total"), tr("ej. 2000"), draft.limitText, { onChange(draft.copy(limitText = it)) })
        RowSeparator()
        LabeledFieldRow(tr("Usado (lo que debes)"), tr("ej. 600"), draft.usedText, { onChange(draft.copy(usedText = it)) })
        CreditCardMath.summary(draft.limit, draft.used)?.let { summary ->
            val use = CreditCardMath.utilization(draft.limit, draft.used) ?: 0.0
            RowSeparator()
            TextRow(summary, color = if (use > 0.3) colors.systemOrange else MonAviBrand.primary, subheadline = true)
        }
    }
    SettingsSection(
        header = tr("Pago"),
        footer = when {
            draft.hasStatementDay -> tr("Antes del corte te recordamos pagar el total para no pagar intereses. La fecha de corte y la de pago están en tu estado de cuenta.")
            draft.hasPaymentDay -> tr("Te avisamos 3 días antes y el mismo día, y registras de qué cuenta salió el pago.")
            else -> tr("Búscala en tu estado de cuenta: los bancos suelen dar la tasa al año.")
        },
    ) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            SegmentedPicker(InterestPeriod.entries, draft.ratePeriod, { it.label }) { onChange(draft.copy(ratePeriod = it)) }
        }
        RowSeparator()
        LabeledFieldRow(
            if (draft.ratePeriod == InterestPeriod.ANNUAL) tr("Interés al año") else tr("Interés al mes"),
            if (draft.ratePeriod == InterestPeriod.ANNUAL) tr("ej. 24") else tr("ej. 2"),
            draft.rateText, { onChange(draft.copy(rateText = it)) }, prefix = null, suffix = "%",
        )
        draft.monthlyRate?.takeIf { it.signum() > 0 }?.let {
            TextRow(CreditCardMath.rateText(it), color = colors.secondaryLabel, caption = true)
        }
        RowSeparator()
        LabeledFieldRow(tr("Pago mínimo"), tr("opcional"), draft.minimumText, { onChange(draft.copy(minimumText = it)) })
        RowSeparator()
        ToggleRow(tr("Tiene día de pago cada mes"), draft.hasPaymentDay, { onChange(draft.copy(hasPaymentDay = it)) })
        if (draft.hasPaymentDay) {
            RowSeparator()
            DayOfMonthRow(tr("Día de pago"), draft.paymentDay) { onChange(draft.copy(paymentDay = it)) }
        }
        RowSeparator()
        ToggleRow(tr("Sé su fecha de corte"), draft.hasStatementDay, { onChange(draft.copy(hasStatementDay = it)) })
        if (draft.hasStatementDay) {
            RowSeparator()
            DayOfMonthRow(tr("Día de corte"), draft.statementDay) { onChange(draft.copy(statementDay = it)) }
        }
    }
}

/** DayOfMonthField: "Día 15" con selector 1–31 y la nota para días > 28. */
@Composable
internal fun app.monavi.ui.components.GroupedSectionScope.DayOfMonthRow(label: String, day: Int, onChange: (Int) -> Unit) {
    MenuPickerRow(label, day, (1..31).toList(), { tr("Día %@", it.toString()) }, onChange)
    if (day > 28) TextRow(tr("Si el mes tiene menos días, contamos el último día del mes."), color = MonAviTheme.colors.secondaryLabel, caption = true)
}

// ---- Nuevo movimiento (AddTransactionView.swift)

internal fun parseTags(text: String): List<String> =
    text.split(' ', ',').map { it.removePrefix("#") }.filter { it.isNotEmpty() }

@Composable
internal fun AddTransactionSheet(model: AccountsModel, userId: String, onDismiss: () -> Unit, store: KeyValueStore = MonAviStores.standard) {
    var movementType by remember { mutableStateOf(MovementType.GASTO) }
    var accountId by remember { mutableStateOf(PrimaryAccount.defaultAccount(model.accounts, false)?.id) }
    var amountText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(TransactionCategory.OTHER) }
    var tagsText by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val advanced = store.getBoolean(DashboardKeys.ADVANCED_MODE) == true
    val scope = rememberCoroutineScope()
    val categories = remember { CategoryUsage.sortedCategories(model.recentTransactions.map { it.category }) }

    fun save() = scope.launch {
        val magnitude = AppCountry.parseAmount(amountText) ?: return@launch
        val account = accountId ?: return@launch
        isSaving = true
        try {
            model.addTransaction(
                NewTransaction(
                    userId, account, movementType.signedAmount(magnitude), movementType,
                    category = if (advanced) category.raw else null,
                    description = description.ifEmpty { null },
                    tags = if (advanced) parseTags(tagsText) else emptyList(),
                    occurredAt = Instant.now(),
                )
            )
            onDismiss()
        } catch (e: Exception) {
            errorMessage = e.localizedMessage ?: e.toString()
        } finally {
            isSaving = false
        }
    }

    IosSheet(onDismissRequest = onDismiss) {
        SheetNavBar(
            tr("Nuevo movimiento"),
            leading = { GlassTextButton(tr("Cancelar"), onDismiss) },
            trailing = { GlassTextButton(tr("Guardar"), { save() }, enabled = accountId != null && amountText.isNotEmpty() && !isSaving, prominent = true) },
        )
        Column(Modifier.fillMaxWidth().padding(top = 8.dp).formScroll(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.padding(horizontal = 16.dp)) {
                MovementTypePicker(MovementType.entries.map { it.option() }, movementType.raw, { option -> movementType = MovementType.fromRaw(option.id) ?: movementType })
            }
            SettingsSection {
                MenuPickerRow(tr("Cuenta"), model.accounts.firstOrNull { it.id == accountId }, model.accounts, { it?.name ?: "" }, { accountId = it?.id })
                RowSeparator()
                FormTextField(tr("Monto"), amountText, { amountText = it }, KeyboardType.Decimal)
                RowSeparator()
                FormTextField(tr("Descripción (opcional)"), description, { description = it })
                if (advanced) {
                    RowSeparator()
                    MenuPickerRow(tr("Categoría (opcional)"), category, categories, { "${it.emoji} ${it.displayName}" }, { category = it })
                    RowSeparator()
                    FormTextField(tr("Etiquetas (ej. #cine #viaje)"), tagsText, { tagsText = it })
                }
                if (errorMessage != null) {
                    RowSeparator()
                    TextRow(errorMessage!!, color = MonAviTheme.colors.systemRed)
                }
            }
        }
    }
}

internal fun MovementType.option() = MovementTypeOption(raw, emoji, displayName, tint)
