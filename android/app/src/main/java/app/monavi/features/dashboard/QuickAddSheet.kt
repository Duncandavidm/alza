package app.monavi.features.dashboard

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.AppCountry
import app.monavi.core.CategoryDisplay
import app.monavi.core.KeyValueStore
import app.monavi.core.MonAviStores
import app.monavi.core.PrimaryAccount
import app.monavi.core.ReviewPrompter
import app.monavi.core.categories.CategoryHistoryLearner
import app.monavi.core.categories.CategoryKeywordGuesser
import app.monavi.core.categories.CategoryUsage
import app.monavi.core.i18n.tr
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.ParsedVoiceTransaction
import app.monavi.data.model.PaymentAdviceResponse
import app.monavi.data.model.TransactionCategory
import app.monavi.data.model.UserCategory
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.SheetNavBar
import app.monavi.ui.components.AmountKeypad
import app.monavi.ui.components.CategoryIcon
import app.monavi.ui.components.MovementSavingOverlay
import app.monavi.ui.components.MovementSavingTiming
import app.monavi.ui.components.MovementTypePicker
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigDecimal

/** CategoryChoice (Core/UserCategoriesStore.swift): una fija o una propia del usuario. */
sealed class CategoryChoice {
    data class BuiltIn(val category: TransactionCategory) : CategoryChoice() {
        override val emoji: String get() = category.emoji
    }
    data class Custom(val name: String, override val emoji: String) : CategoryChoice()

    abstract val emoji: String

    /** Lo que se guarda en `transactions.category`. */
    val storedValue: String
        get() = when (this) {
            is BuiltIn -> category.raw
            is Custom -> name
        }

    val id: String get() = storedValue

    val title: String get() = CategoryDisplay.label(storedValue)

    val builtIn: TransactionCategory? get() = (this as? BuiltIn)?.category

    companion object {
        fun of(category: UserCategory): CategoryChoice = Custom(category.name, category.emoji)

        /** Fija si coincide, propia si está en la caché, y si no (una propia borrada) igual se conserva como propia. */
        fun fromStored(raw: String?): CategoryChoice? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            TransactionCategory.fromRaw(trimmed)?.let { return BuiltIn(it) }
            return Custom(CategoryDisplay.name(trimmed) ?: trimmed, CategoryDisplay.emoji(trimmed) ?: "🏷️")
        }
    }
}

/** Avisos bajo el monto (cupo, saldo, presupuesto). */
data class QuickAddHint(val text: String, val tone: Tone, val warningIcon: Boolean = false, val checkIcon: Boolean = false) {
    enum class Tone { Secondary, Orange, Red, Alert }
}

/**
 * Estado y reglas de "Anotar movimiento" (QuickAddView.swift). La vista solo dibuja;
 * aquí viven el tipo, la cuenta, el monto, la categoría sugerida y los avisos.
 */
class QuickAddState(
    val model: DayJournalModel,
    val existing: FinanceTransaction? = null,
    initialType: MovementType? = null,
    initialAccountId: String? = null,
    private val scope: CoroutineScope? = null,
    private val store: KeyValueStore = MonAviStores.standard,
) {
    private var suggestionJob: Job? = null

    var movementType by mutableStateOf(MovementType.GASTO)
        private set
    private var selectedAccountIdState by mutableStateOf<String?>(null)
    private var amountTextState by mutableStateOf("")
    private var descriptionState by mutableStateOf("")

    var category by mutableStateOf<CategoryChoice?>(null)
    var userPickedCategory by mutableStateOf(false)
    var historyLearner by mutableStateOf(CategoryHistoryLearner(emptyList()))
    var sortedCategories by mutableStateOf(TransactionCategory.entries.toList())
    var userCategories by mutableStateOf<List<UserCategory>>(emptyList())
    var budgets by mutableStateOf<List<BudgetProgress>>(emptyList())
    var isSaving by mutableStateOf(false)
    var showingSavingAnimation by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    /** Eligió «Guardar igual» para este monto y esta cuenta. */
    var negativeConfirmed by mutableStateOf(false)
    /** «Primero anoto el ingreso»: recordatorio de anotar luego el gasto. */
    var guardNote by mutableStateOf<String?>(null)

    var selectedAccountId: String?
        get() = selectedAccountIdState
        set(value) { selectedAccountIdState = value; negativeConfirmed = false }

    var amountText: String
        get() = amountTextState
        set(value) { amountTextState = value; negativeConfirmed = false }

    var description: String
        get() = descriptionState
        set(value) { descriptionState = value; scheduleSuggestion(400) }

    fun setType(type: MovementType) {
        if (type == movementType) return
        movementType = type
        scheduleSuggestion(0)
    }

    init {
        if (existing != null) {
            loadExisting(existing)
        } else {
            initialType?.let { movementType = it }
            initialAccountId?.let { selectedAccountIdState = it }
        }
    }

    val enteredMagnitude: BigDecimal get() = AppCountry.parseAmount(amountText) ?: BigDecimal.ZERO

    /** Movimiento de una factura: solo se cambian la categoría y la descripción. */
    val isInvoiceLocked: Boolean get() = existing?.isFromInvoice == true

    val accountId: String?
        get() = selectedAccountId
            ?: PrimaryAccount.defaultAccount(model.accounts, movementType.isInflow)?.id
            ?: model.defaultAccountId

    val selectedAccount: Account? get() = model.accounts.firstOrNull { it.id == accountId }

    val canSave: Boolean get() = enteredMagnitude.signum() > 0 && !isSaving && accountId != null

    /** Saldo con el que quedaría la cuenta con este gasto; null en ingresos, ediciones, tarjetas y préstamos. */
    val balanceAfterSave: BigDecimal?
        get() {
            if (existing != null || movementType.isInflow || enteredMagnitude.signum() <= 0) return null
            val account = selectedAccount ?: return null
            if (account.type.isLiability) return null
            return account.balance - enteredMagnitude
        }

    /** Otras cuentas que sí alcanzan para este gasto (o tarjetas con cupo). */
    val alternativeAccounts: List<Account>
        get() = model.accounts.filter { other ->
            if (other.id == accountId || other.type == AccountType.LOAN) return@filter false
            if (other.type == AccountType.CREDIT_CARD) return@filter (model.availableCredit(other) ?: BigDecimal.ZERO) >= enteredMagnitude
            other.balance >= enteredMagnitude
        }

    val noMoneyMessage: String
        get() {
            val account = selectedAccount ?: return ""
            val after = balanceAfterSave ?: return ""
            return tr("«%@» tiene %@ y este gasto es de %@: quedaría en -%@. No se puede gastar dinero que no hay. ¿De dónde salió?", account.name, money(account.balance), money(enteredMagnitude), money(after.abs()))
        }

    /** Solo un gasto de verdad pide factura: no un ingreso ni una transferencia. */
    val isRealExpense: Boolean
        get() = movementType == MovementType.GASTO && category != CategoryChoice.BuiltIn(TransactionCategory.TRANSFERS)

    fun accountMenuTitle(account: Account): String {
        val amount = money(account.displayAmount)
        if (account.type != AccountType.CREDIT_CARD) return "${account.name} · $amount"
        model.availableCredit(account)?.let { return tr("%@ · disponible %@", account.name, money(it)) }
        return tr("%@ · debes %@", account.name, amount)
    }

    /** Con la tarjeta elegida: cupo que queda y aviso si se pasa o queda muy arriba (más del 70 %). */
    val creditHint: QuickAddHint?
        get() {
            if (existing != null || movementType.isInflow) return null
            val account = selectedAccount ?: return null
            if (account.type != AccountType.CREDIT_CARD) return null
            val available = model.availableCredit(account) ?: return null
            val limit = model.debtFor(account)?.creditLimit ?: return null
            if (limit.signum() <= 0) return null
            val after = available - enteredMagnitude
            return when {
                enteredMagnitude > available -> QuickAddHint(
                    tr("Este gasto pasa tu cupo disponible (%@). El banco podría rechazarlo o cobrarte sobregiro.", money(available)),
                    QuickAddHint.Tone.Red,
                )
                enteredMagnitude.signum() > 0 && (limit - after).divide(limit, java.math.MathContext.DECIMAL64) > BigDecimal("0.7") -> QuickAddHint(
                    tr("Te quedarían %@ de cupo: estarías usando más del 70%% de tu tarjeta.", money(after)),
                    QuickAddHint.Tone.Orange,
                )
                else -> QuickAddHint(tr("Cupo disponible: %@ de %@", money(available), money(limit)), QuickAddHint.Tone.Secondary)
            }
        }

    /** Aviso en vivo: la cuenta quedaría en negativo o casi vacía. */
    val balanceHint: QuickAddHint?
        get() {
            val after = balanceAfterSave ?: return null
            val account = selectedAccount ?: return null
            return when {
                after.signum() < 0 -> QuickAddHint(
                    tr("«%@» quedaría en -%@. ¿De dónde sale este dinero?", account.name, money(after.abs())),
                    QuickAddHint.Tone.Alert, warningIcon = true,
                )
                account.balance.signum() > 0 && after < account.balance * BigDecimal("0.1") -> QuickAddHint(
                    tr("Te quedarían solo %@ en «%@».", money(after), account.name),
                    QuickAddHint.Tone.Orange,
                )
                else -> null
            }
        }

    /** El presupuesto de la categoría marcada, si hay. */
    val matchingBudget: BudgetProgress?
        get() {
            val builtIn = category?.builtIn ?: return null
            return budgets.firstOrNull { it.budget.category == builtIn.raw }
        }

    val budgetHint: QuickAddHint?
        get() {
            if (movementType != MovementType.GASTO) return null
            val progress = matchingBudget ?: return null
            val remaining = progress.budget.limitAmount - progress.spent - enteredMagnitude
            return if (remaining.signum() >= 0) {
                QuickAddHint(tr("Te quedarian %@.", money(remaining)), QuickAddHint.Tone.Secondary, checkIcon = true)
            } else {
                QuickAddHint(tr("Te pasarias por %@.", money(remaining.abs())), QuickAddHint.Tone.Secondary, warningIcon = true)
            }
        }

    private fun applicableCustom(isInflow: Boolean) = userCategories.filter { it.kind.applies(isInflow) }

    /** Fijas relevantes al tipo, luego las propias, y la elegida al inicio si no está. */
    val chipChoices: List<CategoryChoice>
        get() {
            val builtIns = if (movementType.isInflow) {
                listOf(TransactionCategory.INCOME, TransactionCategory.GIFTS, TransactionCategory.SAVINGS, TransactionCategory.OTHER)
            } else {
                sortedCategories.filter { it != TransactionCategory.INCOME }.take(8)
            }
            val chips = builtIns.map<TransactionCategory, CategoryChoice> { CategoryChoice.BuiltIn(it) }.toMutableList()
            for (custom in applicableCustom(movementType.isInflow)) {
                val choice = CategoryChoice.of(custom)
                if (chips.none { it.id == choice.id }) chips.add(choice)
            }
            category?.let { selected -> if (chips.none { it.id == selected.id }) chips.add(0, selected) }
            return chips
        }

    /** Elección manual: desde aquí la sugerencia automática ya no la cambia. */
    fun selectCategory(choice: CategoryChoice?) {
        category = choice
        userPickedCategory = choice != null
    }

    /** 1) historial, 2) una propia cuyo nombre aparezca, 3) palabras clave de las fijas (y comercios). */
    fun suggestedCategory(text: String, isInflow: Boolean): CategoryChoice? {
        historyLearner.category(text, isInflow)?.let { stored ->
            val choice = CategoryChoice.fromStored(stored)
            if (choice != null && isStillAvailable(choice)) return choice
        }
        val padded = CategoryKeywordGuesser.normalizedPadded(text)
        for (custom in applicableCustom(isInflow)) {
            val name = CategoryKeywordGuesser.normalizedPadded(custom.name).trim()
            if (name.isNotEmpty() && padded.contains(" $name")) return CategoryChoice.of(custom)
        }
        return CategoryKeywordGuesser.category(text, isInflow)?.let { CategoryChoice.BuiltIn(it) }
    }

    /** Una categoría propia que el usuario ya borró no se vuelve a sugerir. */
    private fun isStillAvailable(choice: CategoryChoice): Boolean {
        if (choice !is CategoryChoice.Custom) return true
        val key = CategoryKeywordGuesser.normalizedPadded(choice.name)
        return userCategories.any { CategoryKeywordGuesser.normalizedPadded(it.name) == key }
    }

    /** Sugiere categoría por lo escrito, tras una pausa. Solo si no la eligió a mano. */
    fun scheduleSuggestion(delayMillis: Long) {
        suggestionJob?.cancel()
        val scope = scope ?: return
        if (userPickedCategory) return
        val text = descriptionState
        val isInflow = movementType.isInflow
        suggestionJob = scope.launch {
            if (delayMillis > 0) delay(delayMillis)
            if (userPickedCategory) return@launch
            category = suggestedCategory(text, isInflow)
        }
    }

    fun cancelSuggestion() { suggestionJob?.cancel() }

    /** +/− del teclado: cambia entre gasto e ingreso. */
    fun toggleSign() = setType(if (movementType.isInflow) MovementType.GASTO else MovementType.INGRESO)

    /** Cambia a ingreso para anotar primero de dónde vino el dinero. */
    fun startIncomeFirst() {
        setType(MovementType.INGRESO)
        amountText = ""
        descriptionState = ""
        category = null
        userPickedCategory = false
        guardNote = tr("Anota primero de dónde vino el dinero (sueldo, venta, préstamo…). Después anota el gasto.")
    }

    /** "Pago a proveedor" / "Transferencia" (datos viejos) se cargan como gasto con su categoría. */
    private fun loadExisting(transaction: FinanceTransaction) {
        val (type, forced) = transaction.movementType.quickAddMapping
        movementType = type
        amountTextState = transaction.amount.abs().stripTrailingZeros().toPlainString()
        descriptionState = transaction.description.orEmpty()
        category = forced?.let { CategoryChoice.BuiltIn(it) } ?: CategoryChoice.fromStored(transaction.category)
        userPickedCategory = category != null
    }

    /** Pre-llena el formulario con lo que entendió la voz. */
    fun applyVoice(raw: ParsedVoiceTransaction) {
        val parsed = raw.normalizedForQuickAdd()
        movementType = parsed.movementType
        amountTextState = if (parsed.amount > 0) {
            val whole = Math.rint(parsed.amount) == parsed.amount
            if (whole) String.format(java.util.Locale.US, "%.0f", parsed.amount) else String.format(java.util.Locale.US, "%.2f", parsed.amount)
        } else ""
        negativeConfirmed = false
        descriptionState = parsed.description
        TransactionCategory.fromRaw(parsed.category)?.let {
            category = CategoryChoice.BuiltIn(it)
            userPickedCategory = true
        }
        scheduleSuggestion(0)
    }

    /** Ya guardó una factura en este teléfono (lo recuerda ReviewPrompter). */
    val hasScannedInvoiceBefore: Boolean
        get() = runCatching {
            val raw = store.getString(ReviewPrompter.MOMENTS_KEY) ?: return@runCatching false
            Json.parseToJsonElement(raw).jsonArray.any { it.jsonPrimitive.content == ReviewPrompter.Moment.FIRST_INVOICE.raw }
        }.getOrDefault(false)

    /** Carga lo que ayuda a sugerir: historial (~300), orden por uso, propias y presupuestos. */
    suspend fun loadSupport(backend: DashboardBackend, userId: String) {
        runCatching { backend.userCategories() }.getOrNull()?.let { userCategories = it; CategoryDisplay.updateCache(it) }
        runCatching { backend.budgets(userId) }.getOrNull()?.let { budgets = it }
        val recent = runCatching { backend.fetchRecent(userId, 300) }.getOrDefault(emptyList())
        sortedCategories = CategoryUsage.sortedCategories(recent.map { it.category })
        historyLearner = CategoryHistoryLearner.fromTransactions(recent)
        if (descriptionState.isNotEmpty()) scheduleSuggestion(0)
    }
}

/**
 * Anotar movimiento (QuickAddView.swift): "¿cuánto?" y "¿qué fue?", el tipo como toque
 * opcional y la categoría sugerida. También edita un movimiento ya anotado.
 */
@Composable
internal fun QuickAddSheet(
    model: DayJournalModel,
    onDismiss: () -> Unit,
    backend: DashboardBackend = RepositoryDashboardBackend,
    autoStartVoice: Boolean = false,
    existingTransaction: FinanceTransaction? = null,
    onScanInvoice: ((FinanceTransaction) -> Unit)? = null,
    initialMovementType: MovementType? = null,
    initialAccountId: String? = null,
    onSaved: (FinanceTransaction) -> Unit = {},
    store: KeyValueStore = MonAviStores.standard,
    engine: SpeechEngine? = null,
) {
    val scope = rememberCoroutineScope()
    val userId = currentUserId()
    val destinations = LocalDashboardDestinations.current
    val state = remember { QuickAddState(model, existingTransaction, initialMovementType, initialAccountId, scope, store) }
    val recognizer = rememberVoiceRecognizer(backend, engine)
    var isVoiceMode by remember { mutableStateOf(false) }
    var silenceJob by remember { mutableStateOf<Job?>(null) }
    var showingCategoryPicker by remember { mutableStateOf(false) }
    var showingNoMoney by remember { mutableStateOf(false) }
    var advice by remember { mutableStateOf<PaymentAdviceResponse?>(null) }
    var firstInvoiceOffer by remember { mutableStateOf<FinanceTransaction?>(null) }
    var expenseAwaitingInvoice by remember { mutableStateOf<FinanceTransaction?>(null) }
    var voiceDebtPayment by remember { mutableStateOf<VoiceDebtPayment?>(null) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(userId) { if (userId != null) state.loadSupport(backend, userId) }

    fun startRecording() {
        isVoiceMode = true
        if (!recognizer.isRecording) recognizer.start()
    }
    val requestMic = rememberMicPermission { granted ->
        if (granted) startRecording() else {
            isVoiceMode = true
            recognizer.errorMessage = VoiceError.PermissionDenied.message
        }
    }
    fun startVoice() {
        focusManager.clearFocus()
        isVoiceMode = true
        requestMic()
    }
    fun cancelVoice() {
        silenceJob?.cancel()
        recognizer.cancel()
        isVoiceMode = false
    }
    fun finishVoice() {
        silenceJob?.cancel()
        if (!recognizer.isRecording) return
        scope.launch {
            val raw = recognizer.stopAndParse() ?: return@launch
            if (existingTransaction == null && raw.debtPayment == true) {
                val debt = VoiceDebtMatcher.match(raw.debtName, model.debts)
                if (debt != null) {
                    isVoiceMode = false
                    voiceDebtPayment = VoiceDebtPayment(BigDecimal.valueOf(raw.normalizedForQuickAdd().amount), debt.id)
                    return@launch
                }
            }
            state.applyVoice(raw)
            isVoiceMode = false
        }
    }

    LaunchedEffect(Unit) { if (autoStartVoice && existingTransaction == null) startVoice() }
    // Cada palabra nueva reinicia la cuenta: tras 1.8 s sin hablar, se corta y se interpreta solo.
    LaunchedEffect(recognizer.liveTranscript) {
        if (!isVoiceMode || !recognizer.isRecording || recognizer.liveTranscript.isEmpty()) return@LaunchedEffect
        silenceJob?.cancel()
        silenceJob = scope.launch { delay(1_800); finishVoice() }
    }
    LaunchedEffect(recognizer.endOfSpeechCount) {
        if (recognizer.endOfSpeechCount > 0 && isVoiceMode && recognizer.isRecording) finishVoice()
    }

    fun save() {
        val magnitude = AppCountry.parseAmount(state.amountText) ?: return
        if (existingTransaction != null) {
            scope.launch {
                state.isSaving = true
                try {
                    model.updateTransaction(
                        existingTransaction,
                        magnitude = if (state.isInvoiceLocked) existingTransaction.amount.abs() else magnitude,
                        type = if (state.isInvoiceLocked) existingTransaction.movementType else state.movementType,
                        category = state.category?.storedValue,
                        description = state.description.ifEmpty { null },
                    )
                    onDismiss()
                } catch (e: Exception) {
                    state.errorMessage = e.localizedMessage ?: e.toString()
                } finally {
                    state.isSaving = false
                }
            }
            return
        }
        val uid = userId ?: return
        val account = state.accountId ?: return
        val after = state.balanceAfterSave
        // El guardián: no se gasta dinero que no hay sin decir de dónde sale.
        if (after != null && after.signum() < 0 && !state.negativeConfirmed) {
            showingNoMoney = true
            return
        }
        state.isSaving = true
        focusManager.clearFocus()
        state.cancelSuggestion()
        state.showingSavingAnimation = true
        val type = state.movementType
        scope.launch {
            try {
                val saved = async { model.quickAdd(uid, account, magnitude, state.description, type, state.category?.storedValue) }
                val minDelay = async { delay(MovementSavingTiming.minDisplayMillis(type.isInflow)) }
                val created = saved.await()
                minDelay.await()
                onSaved(created)
                if (type == MovementType.INGRESO) {
                    val response = runCatching { backend.paymentAdvice(uid, magnitude) }.getOrNull()
                    if (response?.hasAdvice == true) {
                        advice = response
                        return@launch
                    }
                }
                if (state.isRealExpense && onScanInvoice != null && store.getBoolean(DashboardKeys.FIRST_INVOICE_OFFERED) != true && !state.hasScannedInvoiceBefore) {
                    store.putBoolean(DashboardKeys.FIRST_INVOICE_OFFERED, true)
                    state.showingSavingAnimation = false
                    firstInvoiceOffer = created
                    return@launch
                }
                if (state.isRealExpense && store.getBoolean(DashboardKeys.ASK_INVOICE_AFTER_EXPENSE) != false && onScanInvoice != null) {
                    state.showingSavingAnimation = false
                    expenseAwaitingInvoice = created
                    return@launch
                }
                onDismiss()
            } catch (e: Exception) {
                state.showingSavingAnimation = false
                state.errorMessage = e.localizedMessage ?: e.toString()
            } finally {
                state.isSaving = false
            }
        }
    }

    IosSheet(onDismissRequest = { cancelVoice(); onDismiss() }) {
        Box(Modifier.fillMaxWidth().fillMaxHeight()) {
            QuickAddContent(
                state = state,
                isEditing = existingTransaction != null,
                onCancel = { cancelVoice(); onDismiss() },
                onSave = ::save,
                onShowAllCategories = { showingCategoryPicker = true },
                onVoice = ::startVoice,
            )
            androidx.compose.animation.AnimatedVisibility(visible = isVoiceMode, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground)) {
                    VoiceListeningView(
                        state = recognizer.listeningState(),
                        onFinish = ::finishVoice,
                        onRetry = { requestMic() },
                        onType = ::cancelVoice,
                        onClose = { cancelVoice(); onDismiss() },
                    )
                }
            }
            if (state.showingSavingAnimation) {
                MovementSavingOverlay(
                    isIncome = state.movementType.isInflow,
                    itemEmoji = state.category?.emoji ?: state.movementType.emoji,
                    description = state.description,
                    amountText = money(state.enteredMagnitude),
                    movementName = state.movementType.displayName,
                )
            }
        }
    }

    if (showingCategoryPicker) {
        CategoryPickerSheet(
            selection = state.category?.builtIn,
            categories = state.sortedCategories,
            onSelect = { state.selectCategory(it?.let { c -> CategoryChoice.BuiltIn(c) }) },
            onDismiss = { showingCategoryPicker = false },
        )
    }

    if (showingNoMoney) {
        ActionSheet(
            title = tr("Esta cuenta no tiene ese dinero"),
            message = state.noMoneyMessage,
            actions = state.alternativeAccounts.take(3).map { other ->
                DialogButton(tr("Lo pagué con %@", other.name)) { showingNoMoney = false; state.selectedAccountId = other.id; save() }
            } + listOf(
                DialogButton(tr("Primero anoto el ingreso")) { showingNoMoney = false; state.startIncomeFirst() },
                DialogButton(tr("Guardar igual"), destructive = true) { showingNoMoney = false; state.negativeConfirmed = true; save() },
            ),
            onDismissRequest = { showingNoMoney = false },
        )
    }

    expenseAwaitingInvoice?.let { expense ->
        DashboardAlert(
            title = tr("¿Te dieron factura?"),
            message = tr("Escanéala y gana cashback. Se une a este gasto, no se anota dos veces."),
            buttons = listOf(
                DialogButton(tr("Escanear factura")) { expenseAwaitingInvoice = null; onDismiss(); onScanInvoice?.invoke(expense) },
                DialogButton(tr("No me dieron")) { expenseAwaitingInvoice = null; onDismiss() },
                DialogButton(tr("No volver a preguntar"), destructive = true) {
                    store.putBoolean(DashboardKeys.ASK_INVOICE_AFTER_EXPENSE, false)
                    expenseAwaitingInvoice = null
                    onDismiss()
                },
            ),
            onDismissRequest = { expenseAwaitingInvoice = null; onDismiss() },
        )
    }

    firstInvoiceOffer?.let { expense ->
        IosSheet(onDismissRequest = { firstInvoiceOffer = null; onDismiss() }) {
            FirstInvoiceOfferContent(
                onScan = { firstInvoiceOffer = null; onDismiss(); onScanInvoice?.invoke(expense) },
                onLater = { firstInvoiceOffer = null; onDismiss() },
            )
        }
    }

    advice?.let { response ->
        destinations.paymentAdvice(response.advice.orEmpty(), response.items.orEmpty()) { advice = null; onDismiss() }
    }

    voiceDebtPayment?.let { request ->
        if (userId != null) {
            CardPaymentSheet(
                userId = userId,
                backend = backend,
                preselectedDebtId = request.debtId,
                prefilledAmount = request.amount,
                onDone = { voiceDebtPayment = null; onDismiss() },
                onDismiss = { voiceDebtPayment = null; onDismiss() },
                initialDebts = model.debts,
                initialAccounts = model.accounts,
            )
        }
    }
}

/**
 * Anotar / editar un movimiento fuera de Hoy (QuickAddView con su propio DayJournalViewModel, como
 * el Resumen de iOS, o AddTransactionView(initialMovementType: .ingreso) desde la revisión de una
 * factura). Carga sus cuentas y deudas; `accounts` las adelanta si quien abre ya las tiene.
 * «Págate primero» y el redondeo salen solos al guardar (TransactionsRepository.add).
 */
@Composable
fun QuickAddEntry(
    onDismiss: () -> Unit,
    existing: FinanceTransaction? = null,
    initialMovementType: MovementType? = null,
    accounts: List<Account> = emptyList(),
    backend: DashboardBackend = RepositoryDashboardBackend,
) {
    val userId = currentUserId()
    val model = remember { DayJournalModel(backend).also { if (accounts.isNotEmpty()) it.accounts = accounts } }
    LaunchedEffect(userId) { if (userId != null) model.refresh(userId) }
    QuickAddSheet(
        model = model,
        onDismiss = onDismiss,
        backend = backend,
        existingTransaction = existing,
        initialMovementType = initialMovementType,
    )
}

/** El formulario sin estado de pantalla (para Hoy y para las capturas). */
@Composable
internal fun QuickAddContent(
    state: QuickAddState,
    isEditing: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onShowAllCategories: () -> Unit,
    onVoice: () -> Unit,
    descriptionFocusedInitially: Boolean = false,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val focusManager = LocalFocusManager.current
    var descriptionFocused by remember { mutableStateOf(descriptionFocusedInitially) }

    Column(Modifier.fillMaxSize()) {
        SheetNavBar(
            if (isEditing) tr("Editar movimiento") else tr("Anotar movimiento"),
            leading = { GlassTextButton(tr("Cancelar"), onCancel) },
        )
        // Como el VStack de iOS: si no cabe todo, el monto se achica (.minimumScaleFactor) y,
        // como último recurso, la parte de arriba se desplaza en vez de cortar los avisos.
        ShrinkToFit(Modifier.weight(1f).fillMaxWidth()) { tight, maxHeight ->
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = 20.dp)
                .clickable(remember { MutableInteractionSource() }, indication = null) { focusManager.clearFocus() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            if (!state.isInvoiceLocked) {
                MovementTypePicker(
                    MovementType.quickAddTypes.map { it.option() },
                    state.movementType.raw,
                    { option -> MovementType.fromRaw(option.id)?.let(state::setType) },
                    Modifier.padding(top = 6.dp),
                    compact = true,
                )
            } else {
                Spacer(Modifier.height(0.dp))
            }
            Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AmountDisplay(state.amountText, state.movementType, shrink = tight)
                if (state.isInvoiceLocked) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Filled.Description, null, Modifier.size(14.dp), tint = colors.secondaryLabel)
                        Text(tr("Monto de la factura · no se puede cambiar"), style = type.footnote.weight(FontWeight.Medium), color = colors.secondaryLabel)
                    }
                }
                EntrySummary(state.category, state.description)
                if (!isEditing && state.model.accounts.size > 1) AccountChip(state)
                state.creditHint?.let { HintText(it, small = false) }
                state.balanceHint?.let { HintText(it, small = false) }
                val note = state.guardNote
                if (note != null && state.movementType.isInflow) {
                    Text(note, style = type.footnote, color = colors.secondaryLabel, textAlign = TextAlign.Center)
                }
                state.budgetHint?.let { HintText(it, small = true) }
                if (state.model.defaultAccountId == null) {
                    Text(
                        tr("Necesitas una cuenta para guardar movimientos — crea una en Ajustes > Cuentas."),
                        style = type.footnote, color = colors.secondaryLabel, textAlign = TextAlign.Center,
                    )
                }
                state.errorMessage?.let { Text(it, style = type.footnote, color = colors.systemRed, textAlign = TextAlign.Center) }
            }
            Spacer(Modifier.height(0.dp))
        }
        }

        // Categorías y "¿Qué fue?" pegados al teclado, siempre a la vista.
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.barBackground)
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 6.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CategoryChips(state.chipChoices, state.category, { state.selectCategory(it) }, onShowAllCategories)
            DescriptionField(
                value = state.description,
                onValueChange = { state.description = it },
                focused = descriptionFocused,
                onFocusChange = { descriptionFocused = it },
                showMic = !isEditing,
                onDone = { focusManager.clearFocus() },
                onVoice = onVoice,
            )
            if (!descriptionFocused && !state.isInvoiceLocked) {
                AmountKeypad(
                    text = state.amountText,
                    onTextChange = { state.amountText = it },
                    isInflow = state.movementType.isInflow,
                    onToggleSign = state::toggleSign,
                )
            }
            SaveButton(
                title = if (isEditing) tr("Guardar cambios") else tr("Guardar"),
                tint = state.movementType.tint,
                enabled = state.canSave,
                onClick = onSave,
            )
        }
    }
}

@Composable
private fun AmountDisplay(amountText: String, movementType: MovementType, shrink: Boolean = false) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val shown = amountText.ifEmpty { "0" }
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = tr("Monto: %@ dólares", shown) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(tr("¿Cuánto?"), style = type.subheadline.weight(FontWeight.Medium), color = colors.secondaryLabel)
        // .minimumScaleFactor(0.5): baja la letra si el monto es largo.
        val size = when {
            shown.length <= 6 -> 64.sp
            shown.length <= 8 -> 52.sp
            else -> 40.sp
        }.let { if (shrink) it * 0.75f else it }
        val style = type.largeTitle.rounded().copy(fontSize = size, lineHeight = size * 1.15f, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (movementType.isInflow) "+" else "−", style = style, color = movementType.tint, maxLines = 1)
            Text("$", style = style, color = colors.secondaryLabel, maxLines = 1)
            Text(shown, style = style, color = if (amountText.isEmpty()) colors.secondaryLabel else colors.label, maxLines = 1)
        }
    }
}

@Composable
private fun EntrySummary(category: CategoryChoice?, description: String) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val tint = if (category == null) colors.secondaryLabel else colors.label
    Row(
        Modifier.background(colors.secondarySystemBackground, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (category != null) {
            Text(category.emoji, style = type.subheadline)
            Text(category.title, style = type.subheadline.weight(FontWeight.SemiBold), color = tint, maxLines = 1)
        } else {
            Icon(Icons.Outlined.LocalOffer, null, Modifier.size(15.dp), tint = tint)
            Text(tr("Sin categoría"), style = type.subheadline, color = tint)
        }
        if (description.isNotBlank()) {
            Text("·", style = type.subheadline, color = tint)
            Text(description, style = type.subheadline, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "De: Cuenta principal ▾" — para elegir de qué cuenta salió el dinero. */
@Composable
private fun AccountChip(state: QuickAddState) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    var expanded by remember { mutableStateOf(false) }
    val current = state.selectedAccount
    Box {
        Row(
            Modifier
                .border(1.dp, colors.separator, CircleShape)
                .clickable(remember { MutableInteractionSource() }, indication = null) { expanded = true }
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .semantics { contentDescription = tr("Cuenta: %@. Toca para cambiar", current?.name ?: tr("sin elegir")) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(accountIcon(current?.type ?: AccountType.CHECKING), null, Modifier.size(16.dp), tint = colors.label)
            Text(if (state.movementType.isInflow) tr("A:") else tr("De:"), style = type.subheadline, color = colors.secondaryLabel)
            Text(current?.name ?: tr("Elegir cuenta"), style = type.subheadline.weight(FontWeight.SemiBold), color = colors.label, maxLines = 1)
            Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(14.dp), tint = colors.secondaryLabel)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            state.model.accounts.forEach { account ->
                DropdownMenuItem(
                    text = { Text(state.accountMenuTitle(account), style = type.body) },
                    leadingIcon = {
                        Icon(if (account.id == state.accountId) Icons.Filled.Check else accountIcon(account.type), null)
                    },
                    onClick = { state.selectedAccountId = account.id; expanded = false },
                )
            }
        }
    }
}

@Composable
private fun HintText(hint: QuickAddHint, small: Boolean) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val color = when (hint.tone) {
        QuickAddHint.Tone.Secondary -> colors.secondaryLabel
        QuickAddHint.Tone.Orange -> colors.systemOrange
        QuickAddHint.Tone.Red -> colors.systemRed
        QuickAddHint.Tone.Alert -> MonAviBrand.alert
    }
    val style = if (small) type.caption else if (hint.tone == QuickAddHint.Tone.Alert) type.footnote.weight(FontWeight.Medium) else type.footnote
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            hint.checkIcon -> Icon(Icons.Filled.CheckCircle, null, Modifier.size(14.dp), tint = MonAviBrand.primary)
            hint.warningIcon -> Icon(Icons.Filled.Warning, null, Modifier.size(14.dp), tint = MonAviBrand.alert)
        }
        Text(hint.text, style = style, color = color, textAlign = TextAlign.Center)
    }
}

/**
 * Mide el contenido a tamaño completo; si no cabe en el alto disponible lo vuelve a componer
 * con `shrink = true` (equivale a `.minimumScaleFactor` de SwiftUI bajo presión vertical).
 */
@Composable
private fun ShrinkToFit(modifier: Modifier, content: @Composable (shrink: Boolean, maxHeight: Dp) -> Unit) {
    SubcomposeLayout(modifier) { constraints ->
        val maxHeightDp = constraints.maxHeight.toDp()
        val probeConstraints = constraints.copy(minHeight = 0, maxHeight = constraints.maxHeight * 3)
        val natural = subcompose("probe") { content(false, maxHeightDp) }
            .maxOfOrNull { it.measure(probeConstraints).height } ?: 0
        val shrink = natural > constraints.maxHeight
        val placeables = subcompose(if (shrink) "small" else "full") { content(shrink, maxHeightDp) }
            .map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) { placeables.forEach { it.place(0, 0) } }
    }
}

/** Fila de categorías junto a "¿Qué fue?". Se desplaza sola hasta la elegida. */
@Composable
private fun CategoryChips(
    choices: List<CategoryChoice>,
    selected: CategoryChoice?,
    onSelect: (CategoryChoice?) -> Unit,
    onShowAll: () -> Unit,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val scroll = rememberScrollState()
    val selectedIndex = choices.indexOfFirst { it.id == selected?.id }
    LaunchedEffect(selected?.id) {
        if (selectedIndex > 0) scroll.animateScrollTo((selectedIndex * 90).coerceAtMost(scroll.maxValue))
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(vertical = 1.dp).semantics { contentDescription = tr("Categoría") },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        choices.forEach { option ->
            val isSelected = selected?.id == option.id
            Text(
                "${option.emoji} ${option.title}",
                style = type.caption.weight(FontWeight.Medium),
                color = if (isSelected) Color.White else colors.label,
                maxLines = 1,
                modifier = Modifier
                    .background(if (isSelected) MonAviBrand.primary else colors.secondarySystemBackground, CircleShape)
                    .clickable { onSelect(if (isSelected) null else option) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        Row(
            Modifier
                .border(BorderStroke(1.5.dp, MonAviBrand.primary), CircleShape)
                .clickable(onClick = onShowAll)
                .padding(horizontal = 12.dp, vertical = 7.dp)
                .semantics { contentDescription = tr("Ver todas las categorías") },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(tr("Todas"), style = type.caption.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(12.dp), tint = MonAviBrand.primary)
        }
    }
}

@Composable
private fun DescriptionField(
    value: String,
    onValueChange: (String) -> Unit,
    focused: Boolean,
    onFocusChange: (Boolean) -> Unit,
    showMic: Boolean,
    onDone: () -> Unit,
    onVoice: () -> Unit,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val focusRequester = remember { FocusRequester() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .background(colors.secondarySystemBackground, RoundedCornerShape(12.dp))
            .clickable(remember { MutableInteractionSource() }, indication = null) { runCatching { focusRequester.requestFocus() } }
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Filled.Edit, null, Modifier.size(17.dp), tint = colors.secondaryLabel)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(tr("¿Qué fue? ej. Almuerzo"), style = type.body, color = colors.tertiaryLabel, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = type.body.copy(color = colors.label),
                cursorBrush = SolidColor(MonAviBrand.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).onFocusChanged { onFocusChange(it.isFocused) },
            )
        }
        if (focused) {
            Text(
                tr("Listo"),
                style = type.subheadline.weight(FontWeight.SemiBold),
                color = MonAviBrand.primary,
                modifier = Modifier.clickable(onClick = onDone).padding(horizontal = 6.dp, vertical = 6.dp),
            )
        } else if (showMic) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(MonAviBrand.primary, CircleShape)
                    .clickable(onClick = onVoice)
                    .semantics { contentDescription = tr("Dictar movimiento") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Mic, null, Modifier.size(17.dp), tint = Color.White)
            }
        }
    }
}

@Composable
private fun SaveButton(title: String, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    val colors = MonAviTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(if (enabled) tint else colors.tertiarySystemFill, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(title, style = MonAviTheme.type.headline, color = if (enabled) Color.White else colors.tertiaryLabel)
    }
}

/** Hoja de la primera factura: aparece una sola vez, justo después del primer gasto. */
@Composable
internal fun ColumnScope.FirstInvoiceOfferContent(onScan: () -> Unit, onLater: () -> Unit) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(
        Modifier.fillMaxWidth().height(420.dp).padding(start = 24.dp, end = 24.dp, bottom = 16.dp).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("🧾", fontSize = 64.sp, modifier = Modifier.padding(top = 24.dp))
        Text(tr("¿Te dieron factura?"), style = type.title2.rounded().weight(FontWeight.Bold), color = colors.label)
        Text(
            tr("Escanea tu primera factura y empieza a ganar cashback. Se une a este gasto, no se anota dos veces."),
            style = type.body, color = colors.secondaryLabel, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().background(MonAviBrand.primary, CircleShape).clickable(onClick = onScan).padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.QrCodeScanner, null, Modifier.size(20.dp), tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text(tr("Escanear mi primera factura"), style = type.headline, color = Color.White)
        }
        Text(
            tr("Ahora no"),
            style = type.subheadline.weight(FontWeight.SemiBold),
            color = colors.secondaryLabel,
            modifier = Modifier.clickable(onClick = onLater).padding(4.dp),
        )
    }
}

/** CategoryPickerSheet.swift: lista completa de categorías con buscador ("Todas"). */
@Composable
internal fun CategoryPickerSheet(
    selection: TransactionCategory?,
    categories: List<TransactionCategory>,
    onSelect: (TransactionCategory?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    IosSheet(onDismissRequest = onDismiss) {
        CategoryPickerContent(selection, categories, query, { query = it }, { onSelect(it); onDismiss() }, onDismiss)
    }
}

@Composable
internal fun CategoryPickerContent(
    selection: TransactionCategory?,
    categories: List<TransactionCategory>,
    query: String,
    onQueryChange: (String) -> Unit,
    onSelect: (TransactionCategory?) -> Unit,
    onClose: () -> Unit,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val trimmed = query.trim()
    val filtered = if (trimmed.isEmpty()) categories else categories.filter { it.raw.contains(trimmed, ignoreCase = true) || it.displayName.contains(trimmed, ignoreCase = true) }
    Column(Modifier.fillMaxWidth().fillMaxHeight()) {
        SheetNavBar(tr("Categoría"), leading = { GlassTextButton(tr("Cerrar"), onClose) })
        Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            SearchBarField(tr("Buscar categoría"), query, onQueryChange)
        }
        Column(Modifier.weight(1f).formScroll().padding(top = 12.dp)) {
            app.monavi.features.settings.SettingsSection {
                if (selection != null) {
                    Text(
                        tr("Sin categoría"),
                        style = type.body,
                        color = colors.secondaryLabel,
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(null) }.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                    RowSeparator()
                }
                filtered.forEachIndexed { index, category ->
                    if (index > 0) RowSeparator(inset = 64.dp)
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(category) }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CategoryIcon(category.emoji, Color(category.argb), size = 36.dp)
                        Text(category.displayName, style = type.body, color = colors.label, modifier = Modifier.weight(1f))
                        if (selection == category) Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = MonAviBrand.primary)
                    }
                }
            }
        }
    }
}
