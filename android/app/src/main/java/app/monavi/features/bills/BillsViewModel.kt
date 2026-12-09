package app.monavi.features.bills

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.L
import app.monavi.data.model.Account
import app.monavi.data.model.Bill
import app.monavi.data.model.BillStatus
import app.monavi.data.model.NewBill
import app.monavi.data.model.PaymentAdviceItem
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.BillsRepository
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

    object Supabase : BillsBackend {
        override suspend fun fetchAll(userId: String) = BillsRepository.fetchAll(userId)
        override suspend fun add(new: NewBill) = BillsRepository.add(new)
        override suspend fun delete(billId: String) = BillsRepository.delete(billId)
        override suspend fun markPaid(bill: Bill, userId: String) = BillsRepository.markPaid(bill, userId)
        override suspend fun accounts(userId: String) = AccountsRepository.fetchAll(userId)
        override suspend fun markAdvicePaid(item: PaymentAdviceItem, userId: String) = PaymentAdviceRepository.markPaid(item, userId)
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
        if (pending.isEmpty()) {
            // TODO(etapa 3): SurplusAdviceService.buildAdvice (no está en core). El aviso ya existe:
            // GroupCReminders.current.sendSurplusAdvice(mensaje). Por ahora no se avisa nada.
        }
    }

    companion object {
        fun pendingOf(bills: List<Bill>): List<Bill> =
            bills.filter { it.status == BillStatus.PENDIENTE }.sortedBy { it.dueDateValue }
    }
}
