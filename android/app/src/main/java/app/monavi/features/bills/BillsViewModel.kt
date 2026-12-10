package app.monavi.features.bills

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.L
import app.monavi.core.SurplusAdvice
import app.monavi.data.model.Account
import app.monavi.data.model.Bill
import app.monavi.data.model.BillStatus
import app.monavi.data.model.NewBill
import app.monavi.data.model.PaymentAdviceItem
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.BillsRepository
import app.monavi.data.repo.DebtsRepository
import app.monavi.data.repo.SavingsRepository
import app.monavi.data.repo.PaymentAdviceRepository
import app.monavi.features.budgets.GroupCReminders

// Port de MonAvi/Features/Bills/BillsViewModel.swift.

/** Lo que estas pantallas le piden a la base (falso en pruebas). */
interface BillsBackend {
    suspend fun fetchAll(userId: String): List<Bill>
    suspend fun add(new: NewBill): Bill
    suspend fun delete(billId: String)
    suspend fun markPaid(bill: Bill, userId: String)
    suspend fun accounts(userId: String): List<Account>
    suspend fun markAdvicePaid(item: PaymentAdviceItem, userId: String)

    /** Consejo para el dinero que quedó al pagar todo (SurplusAdviceService de iOS); null si no hay. */
    suspend fun surplusAdvice(userId: String): String? = null

    object Supabase : BillsBackend {
        override suspend fun fetchAll(userId: String) = BillsRepository.fetchAll(userId)
        override suspend fun add(new: NewBill) = BillsRepository.add(new)
        override suspend fun delete(billId: String) = BillsRepository.delete(billId)
        override suspend fun markPaid(bill: Bill, userId: String) = BillsRepository.markPaid(bill, userId)
        override suspend fun accounts(userId: String) = AccountsRepository.fetchAll(userId)
        override suspend fun markAdvicePaid(item: PaymentAdviceItem, userId: String) = PaymentAdviceRepository.markPaid(item, userId)
        override suspend fun surplusAdvice(userId: String): String? {
            // La suma de los saldos de todas sus cuentas, como iOS.
            val surplus = runCatching { AccountsRepository.fetchAll(userId) }.getOrNull()
                ?.fold(java.math.BigDecimal.ZERO) { sum, account -> sum + account.balance } ?: return null
            val debts = DebtsRepository.fetchActiveByInterest(userId)
            val goals = runCatching { SavingsRepository.fetchGoals(userId) }.getOrDefault(emptyList())
            return SurplusAdvice.build(surplus, debts, goals)
        }
    }
}

class BillsViewModel(private val backend: BillsBackend = BillsBackend.Supabase) {
    var bills by mutableStateOf<List<Bill>>(emptyList())
        private set
    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    /** Las pendientes, de la que vence primero a la última. */
    val pending: List<Bill> get() = pendingOf(bills)

    /** Para pruebas y capturas. */
    fun load(bills: List<Bill>, accounts: List<Account> = emptyList()) {
        this.bills = bills
        this.accounts = accounts
    }

    suspend fun refresh(userId: String) {
        isLoading = true
        try {
            bills = backend.fetchAll(userId)
            GroupCReminders.current.scheduleBillReminders(bills)
        } catch (e: Exception) {
            errorMessage = L("No se pudieron cargar tus cuentas por pagar: %@", e.localizedMessage ?: e.toString())
        } finally {
            isLoading = false
        }
        runCatching { backend.accounts(userId) }.onSuccess { accounts = it }
    }

    suspend fun add(new: NewBill) {
        val created = backend.add(new)
        bills = bills + created
        GroupCReminders.current.scheduleBillReminders(bills)
    }

    suspend fun delete(bill: Bill) {
        backend.delete(bill.id)
        bills = bills.filterNot { it.id == bill.id }
        GroupCReminders.current.scheduleBillReminders(bills)
    }

    /** Marca la cuenta como pagada y registra el gasto real, en un solo paso. */
    suspend fun markPaid(bill: Bill, userId: String) {
        backend.markPaid(bill, userId)
        bills = bills.map { if (it.id == bill.id) it.copy(status = BillStatus.PAGADA) else it }
        GroupCReminders.current.scheduleBillReminders(bills)
        // Ya no queda ninguna por pagar: si sobró dinero, se le avisa qué hacer con él
        // (deuda > meta de ahorro > consejo según el monto).
        if (pending.isEmpty()) {
            runCatching { backend.surplusAdvice(userId) }.getOrNull()?.let { GroupCReminders.current.sendSurplusAdvice(it) }
        }
    }

    companion object {
        fun pendingOf(bills: List<Bill>): List<Bill> =
            bills.filter { it.status == BillStatus.PENDIENTE }.sortedBy { it.dueDateValue }
    }
}
