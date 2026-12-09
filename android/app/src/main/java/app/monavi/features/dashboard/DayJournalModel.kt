package app.monavi.features.dashboard

import app.monavi.core.WeeklyDismissal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.CreditCardSchedule
import app.monavi.core.DaySummary
import app.monavi.core.FinancialSnapshot
import app.monavi.core.KeyValueStore
import app.monavi.core.MonAviCalendar
import app.monavi.core.MonAviStores
import app.monavi.core.MoneyGuard
import app.monavi.core.PrimaryAccount
import app.monavi.core.SpanishDates
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.tr
import app.monavi.core.insights.FinancialHealthInputs
import app.monavi.core.recurring.RecurringDetector
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.Bill
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.Debt
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.IncomeStatus
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.model.SavingsAvailability
import app.monavi.data.model.SavingsGoal
import app.monavi.data.model.WelcomeMissionStatus
import app.monavi.system.reminders.Reminders
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** "Así estuvo tu día" (DayJournalViewModel.DaySummary de iOS). */
data class DayCloseSummary(
    val income: BigDecimal,
    val expense: BigDecimal,
    val mood: DaySummary.Mood,
    val headline: String? = null,
    val dayLabel: String? = null,
)

/**
 * Estado y lógica de Hoy (DayJournalViewModel.swift + los modelos que Hoy refresca:
 * presupuestos, fijos, cuentas por pagar, ahorro, misión de bienvenida, guardián).
 */
class DayJournalModel(
    private val backend: DashboardBackend = RepositoryDashboardBackend,
    private val store: KeyValueStore = MonAviStores.standard,
    private val clock: () -> Instant = Instant::now,
    private val calendar: MonAviCalendar = MonAviCalendar.current,
) {
    var selectedDate by mutableStateOf(clock())
    var transactions by mutableStateOf<List<FinanceTransaction>>(emptyList())
    var accounts by mutableStateOf<List<Account>>(emptyList())
    var debts by mutableStateOf<List<Debt>>(emptyList())
    var isLoading by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)

    var searchQuery by mutableStateOf("")
    var searchResults by mutableStateOf<List<FinanceTransaction>?>(null)
    var isSearchLoading by mutableStateOf(false)

    var budgets by mutableStateOf<List<BudgetProgress>>(emptyList())
    var recurring by mutableStateOf<List<RecurringTransaction>>(emptyList())
    var dismissedTodayIds by mutableStateOf<Set<String>>(emptySet())
    var suggestions by mutableStateOf<List<RecurringDetector.Suggestion>>(emptyList())
    var pendingBills by mutableStateOf<List<Bill>>(emptyList())
    var savingsGoals by mutableStateOf<List<SavingsGoal>>(emptyList())
    var activeGiftsCount by mutableIntStateOf(0)
    var welcomeMission by mutableStateOf<WelcomeMissionStatus?>(null)
    var incomeStatus by mutableStateOf<IncomeStatus?>(null)
    var pointsByTransaction by mutableStateOf<Map<String, Int>>(emptyMap())
    var guardTransactions by mutableStateOf<List<FinanceTransaction>>(emptyList())
    var healthSnapshot by mutableStateOf<FinancialSnapshot?>(null)
    var suggestedPrimaryId by mutableStateOf<String?>(null)
    var hasDgiConsent by mutableStateOf(false)
    var isClosingDay by mutableStateOf(false)
    /** Sube cuando cambian claves guardadas (para que Compose vuelva a leerlas). */
    var prefsRevision by mutableIntStateOf(0)

    val isViewingToday: Boolean get() = calendar.isSameDay(selectedDate, clock())

    val todayIncome: BigDecimal
        get() = transactions.filter { it.amount.signum() > 0 }.fold(BigDecimal.ZERO) { a, t -> a + t.amount }

    val todayExpense: BigDecimal
        get() = transactions.filter { it.amount.signum() < 0 }.fold(BigDecimal.ZERO) { a, t -> a + t.amount.abs() }

    val todayNet: BigDecimal get() = todayIncome - todayExpense

    val totalOverBudget: BigDecimal
        get() = budgets.filter { it.status == BudgetProgress.Status.OVER }
            .fold(BigDecimal.ZERO) { a, p -> a + (p.spent - p.budget.limitAmount) }

    val totalSaved: BigDecimal get() = savingsGoals.fold(BigDecimal.ZERO) { a, g -> a + g.currentAmount }

    val dueToday: List<RecurringTransaction>
        get() = recurring.filter { it.isDueToday(calendar, clock()) && it.id !in dismissedTodayIds }

    val upcomingCards: List<CreditCardSchedule.Upcoming>
        get() = CreditCardSchedule.upcoming(debts, now = clock(), calendar = calendar, store = store)

    val savingsDue: List<Account> get() = accounts.filter { SavingsAvailability.isDue(it, clock(), calendar.zone) }

    /** Cupo libre de una tarjeta con su deuda enlazada (DayJournalViewModel.availableCredit). */
    fun availableCredit(account: Account): BigDecimal? {
        if (account.type != AccountType.CREDIT_CARD) return null
        val debt = debts.firstOrNull { it.id == account.debtId } ?: return null
        val limit = debt.creditLimit ?: return null
        return (limit + account.balance.min(BigDecimal.ZERO)).max(BigDecimal.ZERO)
    }

    /** La cuenta de siempre (DayJournalViewModel.defaultAccountId). */
    val defaultAccountId: String? get() = PrimaryAccount.defaultAccount(accounts)?.id

    /** La deuda enlazada a una tarjeta o préstamo. */
    fun debtFor(account: Account): Debt? = account.debtId?.let { id -> debts.firstOrNull { it.id == id } }

    /** Anotar movimiento (DayJournalViewModel.quickAdd): guarda y lo pone arriba. */
    suspend fun quickAdd(userId: String, accountId: String, magnitude: BigDecimal, description: String, type: MovementType, category: String?): FinanceTransaction {
        val created = backend.addTransaction(newTransaction(userId, accountId, magnitude, type, category, description, clock()))
        transactions = listOf(created) + transactions
        accounts = accounts.map { if (it.id == accountId) it.copy(balance = it.balance + created.amount) else it }
        WidgetRefresher.refresh()
        return created
    }

    /** Corregir un movimiento (DayJournalViewModel.updateTransaction). La cuenta no cambia. */
    suspend fun updateTransaction(transaction: FinanceTransaction, magnitude: BigDecimal, type: MovementType, category: String?, description: String?) {
        val updated = backend.updateTransaction(transaction, magnitude, type, category, description)
        didUpdate(updated, transaction)
    }

    // ---- Carga

    suspend fun refresh(userId: String) {
        isLoading = true
        try {
            val day = selectedDate
            transactions = backend.fetchDay(userId, day).sortedByDescending { it.occurredAt }
            accounts = backend.accounts(userId)
            debts = runCatching { backend.debts(userId) }.getOrDefault(debts)
            // DayJournalViewModel.refresh de iOS: avisos de pago/corte de tarjetas y ahorro que se libera.
            Reminders.scheduleCardPayments(debts)
            Reminders.scheduleSavingsAvailability(accounts)
            errorMessage = null
        } catch (e: Exception) {
            errorMessage = tr("No se pudo cargar tu día: %@", e.localizedMessage ?: e)
        } finally {
            isLoading = false
        }
        pointsByTransaction = runCatching { backend.pointsByTransaction(userId, selectedDate) }.getOrDefault(emptyMap())
        if (suggestedPrimaryId == null && PrimaryAccount.id == null) {
            suggestedPrimaryId = runCatching { backend.mostUsedAccountId(userId, accounts) }.getOrNull()
        }
        WidgetRefresher.refresh()
    }

    /** Presupuestos, fijos, sugerencias, cuentas por pagar, ahorro, regalos, misión, ingresos y salud. */
    suspend fun refreshExtras(userId: String) {
        runCatching { backend.budgets(userId) }.onSuccess {
            budgets = it
            WidgetRefresher.publishBudgets(it)
        }
        recurring = runCatching { backend.recurring(userId) }.getOrDefault(recurring)
        pendingBills = runCatching { backend.pendingBills(userId) }.getOrDefault(pendingBills)
        savingsGoals = runCatching { backend.savingsGoals(userId) }.getOrDefault(savingsGoals)
        activeGiftsCount = runCatching { backend.activeGiftsCount(userId) }.getOrDefault(activeGiftsCount)
        welcomeMission = runCatching { backend.welcomeMission() }.getOrNull()
        incomeStatus = backend.incomeStatus()
        hasDgiConsent = runCatching { backend.hasDgiConsent(userId) }.getOrDefault(false)
        val since = calendar.addDays(clock(), -122)
        val recent = runCatching { backend.fetchSince(userId, since, 3000) }.getOrNull()
        if (recent != null) {
            guardTransactions = recent
            suggestions = recurringSuggestions(userId, recent)
            // RecurringSuggestionsModel de iOS: "¿Ya pagaste X este mes?".
            Reminders.scheduleSuggestedRecurring(suggestions)
        }
        // DayJournalView.refreshGuard de iOS: "«Cuenta» sigue en negativo" mañana a las 9.
        Reminders.scheduleNegativeBalanceReminder(moneyGuard.negativeAccounts)
        if (recent != null) {
            healthSnapshot = runCatching {
                val bits = backend.healthBits(userId)
                val healthSince = calendar.addDays(clock(), -92)
                FinancialHealthInputs.snapshot(
                    recurring = recurring,
                    debts = debts,
                    accounts = accounts,
                    transactions = recent.filter { it.occurredAt >= healthSince },
                    firstGoal = bits?.shortTermGoals?.firstOrNull(),
                    hasVariableIncome = bits?.hasVariableIncome ?: false,
                    now = clock(),
                )
            }.getOrNull()
        }
    }

    fun recurringSuggestions(userId: String, rows: List<FinanceTransaction>): List<RecurringDetector.Suggestion> {
        val since = calendar.addDays(clock(), -95)
        val entries = rows.filter { it.movementType == MovementType.GASTO && it.occurredAt >= since }.mapNotNull { row ->
            val description = row.description?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            RecurringDetector.Entry(description, row.amount.abs(), row.occurredAt, row.accountId, row.category)
        }
        val dismissed = readStringArray(DashboardKeys.recurringSuggestionsDismissed(userId)).toSet()
        return RecurringDetector.suggestions(entries, recurring.map { it.name }, dismissed, clock(), calendar).take(2)
    }

    // ---- Búsqueda

    suspend fun search(userId: String) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            searchResults = null
            return
        }
        isSearchLoading = true
        try {
            searchResults = backend.search(userId, query)
        } catch (e: Exception) {
            errorMessage = tr("No se pudo buscar: %@", e.localizedMessage ?: e)
        } finally {
            isSearchLoading = false
        }
    }

    fun clearSearch() {
        searchQuery = ""
        searchResults = null
    }

    // ---- Movimientos

    /** Después de guardar desde Anotar: entra arriba en la lista y ajusta el saldo local. */
    fun didAdd(transaction: FinanceTransaction) {
        if (calendar.isSameDay(transaction.occurredAt, selectedDate)) transactions = listOf(transaction) + transactions
        accounts = accounts.map { if (it.id == transaction.accountId) it.copy(balance = it.balance + transaction.amount) else it }
        WidgetRefresher.refresh()
    }

    fun didUpdate(updated: FinanceTransaction, old: FinanceTransaction) {
        transactions = transactions.map { if (it.id == updated.id) updated else it }
        searchResults = searchResults?.map { if (it.id == updated.id) updated else it }
        val delta = updated.amount - old.amount
        accounts = accounts.map { if (it.id == old.accountId) it.copy(balance = it.balance + delta) else it }
        WidgetRefresher.refresh()
    }

    suspend fun delete(transaction: FinanceTransaction) {
        try {
            backend.deleteTransaction(transaction)
            transactions = transactions.filterNot { it.id == transaction.id }
            searchResults = searchResults?.filterNot { it.id == transaction.id }
            accounts = accounts.map { if (it.id == transaction.accountId) it.copy(balance = it.balance - transaction.amount) else it }
            WidgetRefresher.refresh()
        } catch (e: Exception) {
            errorMessage = tr("No se pudo eliminar: %@", e.localizedMessage ?: e)
        }
    }

    // ---- Cerrar el día

    suspend fun closeDaySummary(userId: String): DayCloseSummary? {
        isClosingDay = true
        try {
            val past = runCatching { backend.pastDailyNets(userId, 7) }.getOrDefault(emptyList())
            markDayClosed(userId, selectedDate)
            return DayCloseSummary(todayIncome, todayExpense, DaySummary.mood(todayNet, past))
        } finally {
            isClosingDay = false
        }
    }

    fun markDayClosed(userId: String, day: Instant) {
        val key = DashboardKeys.closedDays(userId)
        val label = dayKey(day)
        val days = (readStringArray(key) + label).distinct().takeLast(30)
        writeStringArray(key, days)
    }

    fun isDayClosed(userId: String, day: Instant): Boolean = dayKey(day) in readStringArray(DashboardKeys.closedDays(userId))

    /** Si ayer hubo movimientos y no se cerró el día, se muestra el resumen de ayer una vez. */
    suspend fun previousDaySummaryIfNeeded(userId: String): DayCloseSummary? {
        val yesterday = calendar.addDays(calendar.startOfDay(clock()), -1)
        if (isDayClosed(userId, yesterday)) return null
        val rows = runCatching { backend.fetchDay(userId, yesterday) }.getOrNull() ?: return null
        if (rows.isEmpty()) return null
        val income = rows.filter { it.amount.signum() > 0 }.fold(BigDecimal.ZERO) { a, t -> a + t.amount }
        val expense = rows.filter { it.amount.signum() < 0 }.fold(BigDecimal.ZERO) { a, t -> a + t.amount.abs() }
        val past = runCatching { backend.pastDailyNets(userId, 8) }.getOrDefault(emptyList())
        markDayClosed(userId, yesterday)
        val date = calendar.localDate(yesterday)
        val weekday = SpanishDates.weekdayName(MonAviCalendar.weekdayOf(date.dayOfWeek))
        val month = SpanishDates.monthName(date.monthValue)
        val label = (if (AppLanguage.current == AppLanguage.ENGLISH) "$weekday, $month ${date.dayOfMonth}" else "$weekday ${date.dayOfMonth} de $month")
            .replaceFirstChar { it.uppercase() }
        return DayCloseSummary(income, expense, DaySummary.mood(income - expense, past), tr("Así estuvo tu día de ayer"), label)
    }

    private fun dayKey(day: Instant): String = calendar.localDate(day).format(DateTimeFormatter.ISO_LOCAL_DATE)

    // ---- Fijos y sugerencias

    fun dismissReminder(item: RecurringTransaction) {
        dismissedTodayIds = dismissedTodayIds + item.id
    }

    suspend fun confirmRecurring(item: RecurringTransaction, userId: String, amount: BigDecimal?) {
        try {
            backend.logRecurringPayment(item, userId, amount)
            dismissedTodayIds = dismissedTodayIds + item.id
            refresh(userId)
            recurring = runCatching { backend.recurring(userId) }.getOrDefault(recurring)
        } catch (e: Exception) {
            errorMessage = tr("No se pudo registrar el pago: %@", e.localizedMessage ?: e)
        }
    }

    fun dismissSuggestion(suggestion: RecurringDetector.Suggestion, userId: String) {
        val key = DashboardKeys.recurringSuggestionsDismissed(userId)
        writeStringArray(key, (readStringArray(key) + suggestion.id).distinct().takeLast(200))
        suggestions = suggestions.filterNot { it.id == suggestion.id }
    }

    suspend fun acceptSuggestion(suggestion: RecurringDetector.Suggestion, userId: String, paidAmount: BigDecimal?) {
        try {
            backend.saveRecurringSuggestion(
                suggestion.name, paidAmount ?: suggestion.amount, suggestion.dayOfMonth, suggestion.accountId,
                suggestion.category, userId, logPayment = paidAmount != null,
            )
            suggestions = suggestions.filterNot { it.id == suggestion.id }
            recurring = runCatching { backend.recurring(userId) }.getOrDefault(recurring)
            if (paidAmount != null) refresh(userId)
        } catch (e: Exception) {
            errorMessage = tr("No se pudo guardar el pago fijo: %@", e.localizedMessage ?: e)
        }
    }

    // ---- Cuenta principal

    val everydayAccounts: List<Account> get() = accounts.filter { !it.type.isReserve && !it.type.isLiability }

    /** «¿X es tu cuenta principal?»: nunca eligió una y tiene 2+ cuentas del día a día. */
    val primaryPromptAccount: Account?
        get() {
            prefsRevision
            if (PrimaryAccount.id != null || store.getBoolean(DashboardKeys.PRIMARY_PROMPT_DISMISSED) == true) return null
            val everyday = everydayAccounts
            if (everyday.size < 2) return null
            return accounts.firstOrNull { it.id == suggestedPrimaryId } ?: everyday.first()
        }

    suspend fun setPrimary(accountId: String) {
        runCatching { backend.setPrimaryAccount(accountId) }
            .onSuccess { PrimaryAccount.cache(accountId) }
            .onFailure { errorMessage = tr("No se pudo marcar como principal. Revisa tu conexión e inténtalo de nuevo.") }
        prefsRevision++
    }

    fun dismissPrimaryPrompt() {
        store.putBoolean(DashboardKeys.PRIMARY_PROMPT_DISMISSED, true)
        prefsRevision++
    }

    // ---- Guardián y alertas

    val moneyGuard: MoneyGuard
        get() = MoneyGuard(accounts, guardTransactions, budgets, pendingBills, now = clock(), calendar = calendar)

    fun visibleWarnings(): List<MoneyGuard.Warning> {
        prefsRevision
        return moneyGuard.warnings.filterNot { isGuardDismissed(it) }.take(3)
    }

    private fun guardKey(warning: MoneyGuard.Warning): String =
        if (warning.id in setOf("overspending-month", "pace-month", "no-income", "draining-reserves")) "month-balance" else warning.id

    private fun guardDismissed(): Map<String, Double> = runCatching {
        Json.parseToJsonElement(store.getString(DashboardKeys.GUARD_DISMISSED) ?: "{}").jsonObject
            .mapNotNull { (k, v) -> (v as? JsonPrimitive)?.doubleOrNull?.let { k to it } }.toMap()
    }.getOrDefault(emptyMap())

    fun isGuardDismissed(warning: MoneyGuard.Warning): Boolean {
        val stamp = guardDismissed()[guardKey(warning)] ?: return false
        val closedAt = Instant.ofEpochMilli((stamp * 1000).toLong())
        if (warning.id.startsWith("negative-") || warning.id == "bills-week") {
            return clock().epochSecond - closedAt.epochSecond < 3 * 24 * 3600
        }
        return calendar.isSameMonth(closedAt, clock())
    }

    fun dismissGuard(warning: MoneyGuard.Warning) {
        val now = clock().epochSecond.toDouble()
        val map = guardDismissed().filter { now - it.value < 40 * 24 * 3600 } + (guardKey(warning) to now)
        store.putString(DashboardKeys.GUARD_DISMISSED, buildJsonObject { map.forEach { (k, v) -> put(k, JsonPrimitive(v)) } }.toString())
        prefsRevision++
    }

    val debtAlert: FinancialSnapshot.Alert?
        get() {
            prefsRevision
            val alert = healthSnapshot?.takeIf { it.hasEnoughData }?.debtAlert ?: return null
            val title = store.getString(DashboardKeys.DEBT_ALERT_DISMISSED_TITLE)
            val at = store.getDouble(DashboardKeys.DEBT_ALERT_DISMISSED_AT) ?: 0.0
            if (title == alert.title && clock().epochSecond - at < 7 * 24 * 3600) return null
            return alert
        }

    fun dismissDebtAlert(alert: FinancialSnapshot.Alert) {
        store.putString(DashboardKeys.DEBT_ALERT_DISMISSED_TITLE, alert.title)
        store.putDouble(DashboardKeys.DEBT_ALERT_DISMISSED_AT, clock().epochSecond.toDouble())
        prefsRevision++
    }

    val healthLevel: FinancialSnapshot.Health?
        get() = healthSnapshot?.takeIf { it.hasEnoughData }?.health

    /** La X de «Tu salud financiera»: oculta hasta el lunes (WeeklyDismissal). */
    val isHealthLevelHidden: Boolean
        get() {
            prefsRevision
            return WeeklyDismissal.isHidden(store.getDouble(DashboardKeys.HEALTH_LEVEL_DISMISSED_AT) ?: 0.0, clock())
        }

    fun dismissHealthLevel() {
        store.putDouble(DashboardKeys.HEALTH_LEVEL_DISMISSED_AT, clock().epochSecond.toDouble())
        prefsRevision++
    }

    fun flag(key: String): Boolean {
        prefsRevision
        return store.getBoolean(key) == true
    }

    fun setFlag(key: String, value: Boolean) {
        store.putBoolean(key, value)
        prefsRevision++
    }

    // ---- Misión de bienvenida

    suspend fun claimWelcomeMission(): Result<String> = runCatching {
        val result = backend.claimWelcomeMission()
        if (!result.ok) error(result.error ?: "claim")
        welcomeMission = welcomeMission?.copy(claimed = true)
        val reward = result.reward ?: welcomeMission?.reward ?: ""
        if (result.kind == "cupon") {
            tr("Te ganaste %@ en %@. Lo tienes en «Mis canjes».", reward, result.merchant ?: "")
        } else {
            tr("Te ganaste %@ de cashback. ¡Sigue así!", app.monavi.core.Cashback.format(result.cashbackCents ?: 0))
        }
    }

    // ---- Presupuestos: "¡Mes cumplido!"

    suspend fun lastMonthCelebration(userId: String): String? {
        val now = calendar.localDate(clock())
        val last = now.minusMonths(1)
        val key = DashboardKeys.celebratedBudgetMonth(last.year, last.monthValue)
        if (store.getBoolean(key) == true) return null
        val within = runCatching { backend.lastMonthWithinAllBudgets(budgets, userId) }.getOrNull() ?: return null
        store.putBoolean(key, true)
        if (!within) return null
        return tr("Cerraste %@ dentro de todos tus presupuestos. ¡Así se hace!", SpanishDates.monthName(last.monthValue))
    }

    // ---- Persistencia simple de listas

    private fun readStringArray(key: String): List<String> = runCatching {
        Json.decodeFromString<List<String>>(store.getString(key) ?: "[]")
    }.getOrDefault(emptyList())

    private fun writeStringArray(key: String, values: List<String>) {
        store.putString(key, Json.encodeToString(values))
    }

    companion object {
        fun selectedDayStart(date: LocalDate, calendar: MonAviCalendar = MonAviCalendar.current): Instant = calendar.startOfDay(date)

        /** Nuevo movimiento a partir del formulario (QuickAddViewModel.save). */
        fun newTransaction(userId: String, accountId: String, magnitude: BigDecimal, type: MovementType, category: String?, description: String?, at: Instant) =
            NewTransaction(userId, accountId, type.signedAmount(magnitude), type, category, description?.takeIf { it.isNotBlank() }, occurredAt = at)
    }
}
