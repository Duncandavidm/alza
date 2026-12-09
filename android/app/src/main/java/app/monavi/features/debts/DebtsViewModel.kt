package app.monavi.features.debts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import app.monavi.core.CardPaymentTracker
import app.monavi.core.L
import app.monavi.core.sumOfDecimal
import app.monavi.data.model.Account
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.NewDebt
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.DebtsRepository
import app.monavi.data.repo.PaymentAdviceRepository
import app.monavi.features.insights.CelebrationCenter
import app.monavi.features.insights.GroupDHooks
import app.monavi.features.insights.localizedDescription
import app.monavi.ui.components.CelebrationEvent
import java.math.BigDecimal

// Port de MonAvi/Features/Debts/DebtsViewModel.swift.

/** Las llamadas de red de Deudas (interfaz para probar el view model sin Supabase). */
interface DebtsBackend {
    suspend fun fetchDebts(userId: String): List<Debt>
    suspend fun setCreditLimit(debtId: String, limit: BigDecimal)
    suspend fun setPaymentDay(debtId: String, day: Int)
    suspend fun update(
        debt: Debt,
        creditor: String,
        balance: BigDecimal,
        creditLimit: BigDecimal?,
        interestRateMonthly: BigDecimal?,
        minimumPayment: BigDecimal?,
        paymentDay: Int?,
        statementDay: Int?,
        dueDate: String?,
        isOverdue: Boolean,
    ): Debt
    suspend fun add(new: NewDebt): Debt
    suspend fun delete(debtId: String)

    /** QuickDebtPaymentView: las cuentas de la persona (la más vieja primero). */
    suspend fun fetchAccounts(userId: String): List<Account>

    /** `PaymentAdviceActions.payDebt`. Devuelve true si con este pago la deuda quedó pagada. */
    suspend fun payDebt(debt: Debt, amount: BigDecimal, accountId: String, userId: String): Boolean
}

object SupabaseDebtsBackend : DebtsBackend {
    override suspend fun fetchDebts(userId: String) = DebtsRepository.fetchAll(userId)
    override suspend fun setCreditLimit(debtId: String, limit: BigDecimal) = DebtsRepository.setCreditLimit(debtId, limit)
    override suspend fun setPaymentDay(debtId: String, day: Int) = DebtsRepository.setPaymentDay(debtId, day)
    override suspend fun update(
        debt: Debt,
        creditor: String,
        balance: BigDecimal,
        creditLimit: BigDecimal?,
        interestRateMonthly: BigDecimal?,
        minimumPayment: BigDecimal?,
        paymentDay: Int?,
        statementDay: Int?,
        dueDate: String?,
        isOverdue: Boolean,
    ) = DebtsRepository.update(debt, creditor, balance, creditLimit, interestRateMonthly, minimumPayment, paymentDay, statementDay, dueDate, isOverdue)
    override suspend fun add(new: NewDebt) = DebtsRepository.add(new)
    override suspend fun delete(debtId: String) = DebtsRepository.delete(debtId)
    override suspend fun fetchAccounts(userId: String) = AccountsRepository.fetchAll(userId)

    override suspend fun payDebt(debt: Debt, amount: BigDecimal, accountId: String, userId: String): Boolean {
        // Tarjeta con su cuenta: es una transferencia y la deuda baja sola (no se celebra aquí,
        // igual que iOS). Sin cuenta vinculada se descuenta el saldo: si llega a 0, se celebra.
        val linked = AccountsRepository.linkedAccountId(debt.id)
        PaymentAdviceRepository.payDebt(debt.id, amount, accountId, debt.creditor, userId)
        return (linked == null || linked == accountId) && debt.balance.signum() > 0 && amount >= debt.balance
    }
}

class DebtsViewModel(private val backend: DebtsBackend = SupabaseDebtsBackend) : ViewModel() {
    var debts by mutableStateOf<List<Debt>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    val totalActiveBalance: BigDecimal
        get() = debts.filter { it.status != DebtStatus.PAID_OFF }.sumOfDecimal { it.balance }

    suspend fun refresh(userId: String) {
        isLoading = true
        try {
            debts = backend.fetchDebts(userId)
            GroupDHooks.scheduleCardPayments(debts)
        } catch (e: Exception) {
            errorMessage = L("No se pudo cargar tus deudas: %@", e.localizedDescription())
        } finally {
            isLoading = false
        }
    }

    /** Cupo total de una tarjeta (para ver cuánto del cupo se usa). */
    suspend fun setCreditLimit(limit: BigDecimal, debt: Debt) {
        try {
            backend.setCreditLimit(debt.id, limit)
            debts = debts.map { if (it.id == debt.id) it.copy(creditLimit = limit) else it }
        } catch (e: Exception) {
            errorMessage = L("No se pudo guardar el cupo: %@", e.localizedDescription())
        }
    }

    /** Día del mes en que vence (para avisar y registrar el pago). */
    suspend fun setPaymentDay(day: Int, debt: Debt) {
        try {
            backend.setPaymentDay(debt.id, day)
            debts = debts.map { if (it.id == debt.id) it.copy(paymentDay = day) else it }
            GroupDHooks.scheduleCardPayments(debts)
        } catch (e: Exception) {
            errorMessage = L("No se pudo guardar el día de pago: %@", e.localizedDescription())
        }
    }

    /** Editar una deuda (lanza el error para que la hoja lo muestre). */
    suspend fun update(
        debt: Debt,
        creditor: String,
        balance: BigDecimal,
        creditLimit: BigDecimal?,
        interestRateMonthly: BigDecimal?,
        minimumPayment: BigDecimal?,
        paymentDay: Int?,
        statementDay: Int? = null,
        dueDate: String?,
        isOverdue: Boolean,
    ) {
        val updated = backend.update(debt, creditor, balance, creditLimit, interestRateMonthly, minimumPayment, paymentDay, statementDay, dueDate, isOverdue)
        debts = debts.map { if (it.id == debt.id) updated else it }
        GroupDHooks.scheduleCardPayments(debts)
    }

    suspend fun add(new: NewDebt): Debt {
        val created = backend.add(new)
        debts = debts + created
        return created
    }

    suspend fun delete(debt: Debt) {
        try {
            backend.delete(debt.id)
            debts = debts.filter { it.id != debt.id }
        } catch (e: Exception) {
            errorMessage = L("No se pudo borrar: %@", e.localizedDescription())
        }
    }

    // ---- QuickDebtPaymentView ----

    suspend fun fetchAccounts(userId: String): List<Account> = runCatching { backend.fetchAccounts(userId) }.getOrDefault(emptyList())

    /**
     * Registra el pago (nunca más de lo que se debe), marca la tarjeta como pagada este mes y,
     * si la deuda quedó en cero, lo celebra («Premios por avanzar», 1.1.5).
     */
    suspend fun pay(debt: Debt, amount: BigDecimal, accountId: String, userId: String) {
        val paid = amount.min(debt.balance)
        val paidOff = backend.payDebt(debt, paid, accountId, userId)
        CardPaymentTracker.markPaid(debt.id)
        // Ya pagó: fuera el "Hoy vence tu tarjeta" de este mes (solo con las deudas cargadas).
        if (debts.isNotEmpty()) GroupDHooks.scheduleCardPayments(debts)
        if (paidOff) {
            CelebrationCenter.celebrate(
                CelebrationEvent(
                    emoji = "🎉",
                    title = L("¡Deuda pagada!"),
                    message = L("Terminaste de pagar %@. Lo que pagabas ahí ahora puede ir a tu siguiente deuda o a tu ahorro.", debt.creditor),
                )
            )
            GroupDHooks.happyMoment()
        }
    }
}
