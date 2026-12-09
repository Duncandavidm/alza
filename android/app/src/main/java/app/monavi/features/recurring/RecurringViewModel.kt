package app.monavi.features.recurring

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.KeyValueStore
import app.monavi.core.L
import app.monavi.core.MonAviStores
import app.monavi.core.recurring.RecurringDetector
import app.monavi.data.model.Account
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewRecurringTransaction
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.RecurringRepository
import app.monavi.data.repo.TransactionsRepository
import app.monavi.features.budgets.GroupCReminders
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale

// Port de RecurringTransactionsViewModel.swift y RecurringSuggestionsModel.swift.

/** Lo que estas pantallas le piden a la base (falso en pruebas). */
interface RecurringBackend {
    suspend fun fetchAll(userId: String): List<RecurringTransaction>
    suspend fun add(new: NewRecurringTransaction): RecurringTransaction
    suspend fun delete(itemId: String)
    suspend fun logPayment(item: RecurringTransaction, userId: String, amount: BigDecimal?): Instant
    suspend fun accounts(userId: String): List<Account>
    suspend fun transactionsSince(userId: String, since: Instant): List<FinanceTransaction>
    suspend fun saveSuggestion(suggestion: RecurringDetector.Suggestion, amount: BigDecimal, userId: String, logPayment: Boolean)

    object Supabase : RecurringBackend {
        override suspend fun fetchAll(userId: String) = RecurringRepository.fetchAll(userId)
        override suspend fun add(new: NewRecurringTransaction) = RecurringRepository.add(new)
        override suspend fun delete(itemId: String) = RecurringRepository.delete(itemId)
        override suspend fun logPayment(item: RecurringTransaction, userId: String, amount: BigDecimal?) =
            RecurringRepository.logPayment(item, userId, amount)
        override suspend fun accounts(userId: String) = AccountsRepository.fetchAll(userId)
        override suspend fun transactionsSince(userId: String, since: Instant) = TransactionsRepository.fetchSince(userId, since)
        override suspend fun saveSuggestion(suggestion: RecurringDetector.Suggestion, amount: BigDecimal, userId: String, logPayment: Boolean) =
            RecurringRepository.saveSuggestion(
                suggestion.name, amount, suggestion.dayOfMonth, suggestion.accountId, suggestion.category, userId, logPayment,
            )
    }
}

/**
 * Recurrentes del usuario. Público para Hoy (grupo B): `dueToday`, `confirmPayment` y
 * `dismissReminder` son la tarjeta «¿Ya pagaste...?».
 */
class RecurringViewModel(private val backend: RecurringBackend = RecurringBackend.Supabase) {
    var items by mutableStateOf<List<RecurringTransaction>>(emptyList())
        private set
    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
    private var dismissedTodayIds by mutableStateOf<Set<String>>(emptySet())

    val dueToday: List<RecurringTransaction>
        get() = items.filter { it.isDueToday() && it.id !in dismissedTodayIds }

    /** Para pruebas y capturas. */
    fun load(items: List<RecurringTransaction>, accounts: List<Account> = emptyList()) {
        this.items = items
        this.accounts = accounts
    }

    suspend fun refresh(userId: String) {
        isLoading = true
        try {
            items = backend.fetchAll(userId)
            GroupCReminders.current.scheduleRecurringReminders(items)
        } catch (e: Exception) {
            errorMessage = L("No se pudieron cargar tus recurrentes: %@", e.localizedMessage ?: e.toString())
        } finally {
            isLoading = false
        }
    }

    /** `DashboardViewModel.refresh` (solo las cuentas, para el Picker «Cuenta»). */
    suspend fun refreshAccounts(userId: String) {
        runCatching { backend.accounts(userId) }.onSuccess { accounts = it }
    }

    suspend fun add(new: NewRecurringTransaction) {
        val created = backend.add(new)
        items = items + created
        GroupCReminders.current.scheduleRecurringReminders(items)
    }

    suspend fun delete(item: RecurringTransaction) {
        backend.delete(item.id)
        items = items.filterNot { it.id == item.id }
        GroupCReminders.current.scheduleRecurringReminders(items)
    }

    /** Registra el pago de hoy (crea el movimiento real). `amount` null = el de siempre. */
    suspend fun confirmPayment(item: RecurringTransaction, userId: String, amount: BigDecimal? = null) {
        val today = backend.logPayment(item, userId, amount)
        items = items.map { if (it.id == item.id) it.copy(lastLoggedOn = today) else it }
        GroupCReminders.current.scheduleRecurringReminders(items)
    }

    /** "Todavía no": solo deja de recordarlo por hoy (local, no se guarda). */
    fun dismissReminder(item: RecurringTransaction) {
        dismissedTodayIds = dismissedTodayIds + item.id
    }
}

/**
 * Gastos que se repiten (RecurringDetector): la tarjeta de Hoy (grupo B) usa esto para
 * guardar o descartar. Los descartados se guardan en "monavi.recurringSuggestions.dismissed.<id>"
 * (en Android, la lista va como JSON en una sola cadena).
 */
class RecurringSuggestionsModel(
    private val backend: RecurringBackend = RecurringBackend.Supabase,
    var store: KeyValueStore = MonAviStores.standard,
) {
    var suggestions by mutableStateOf<List<RecurringDetector.Suggestion>>(emptyList())
        private set

    suspend fun refresh(userId: String, existing: List<RecurringTransaction>, now: Instant = Instant.now()) {
        val rows = runCatching { backend.transactionsSince(userId, now.minus(95, ChronoUnit.DAYS)) }.getOrNull() ?: return
        val entries = rows.filter { it.movementType == MovementType.GASTO }.mapNotNull { row ->
            val description = row.description
            if (description.isNullOrEmpty()) null
            else RecurringDetector.Entry(description, row.amount.abs(), row.occurredAt, row.accountId, row.category)
        }
        val dismissed = dismissed(store, userId).toSet()
        val found = RecurringDetector.suggestions(entries, existing.map { it.name }, dismissed, now)
        suggestions = found.take(2)
        GroupCReminders.current.scheduleSuggestedRecurring(suggestions)
    }

    fun dismiss(suggestion: RecurringDetector.Suggestion, userId: String) {
        markDismissed(store, suggestion.id, userId)
        suggestions = suggestions.filterNot { it.id == suggestion.id }
        GroupCReminders.current.scheduleSuggestedRecurring(suggestions)
    }

    /** Lo guarda como pago fijo y, si `paidAmount` no es null, anota el pago de este mes. */
    suspend fun accept(suggestion: RecurringDetector.Suggestion, userId: String, paidAmount: BigDecimal?, recurring: RecurringViewModel) {
        backend.saveSuggestion(suggestion, paidAmount ?: suggestion.amount, userId, logPayment = paidAmount != null)
        suggestions = suggestions.filterNot { it.id == suggestion.id }
        GroupCReminders.current.scheduleSuggestedRecurring(suggestions)
        recurring.refresh(userId)
    }

    companion object {
        fun dismissedKey(userId: String): String = "monavi.recurringSuggestions.dismissed.${userId.uppercase(Locale.ROOT)}"

        private val listSerializer = ListSerializer(String.serializer())

        fun dismissed(store: KeyValueStore, userId: String): List<String> =
            store.getString(dismissedKey(userId))?.let { runCatching { Json.decodeFromString(listSerializer, it) }.getOrNull() } ?: emptyList()

        /** "No es un gasto fijo": no se vuelve a proponer (se guardan los últimos 200). */
        fun markDismissed(store: KeyValueStore, key: String, userId: String) {
            val list = dismissed(store, userId)
            if (key in list) return
            store.putString(dismissedKey(userId), Json.encodeToString(listSerializer, (list + key).takeLast(200)))
        }
    }
}
