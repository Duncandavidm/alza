package app.monavi.data.repo

import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.NewDebt
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal

/**
 * Features/Debts/DebtsViewModel.swift (+ AddAccountView, Onboarding,
 * DayJournalViewModel, FinancialHealthView, BudgetPlanContext,
 * SurplusAdviceService). Reprogramar los avisos de pago de tarjeta
 * (`NotificationManager.scheduleCardPayments`) queda para quien llama.
 */
object DebtsRepository {
    private const val TABLE = "debts"

    /** Primero las vencidas, luego la de mayor saldo. */
    suspend fun fetchAll(userId: String): List<Debt> =
        db.from(TABLE).select {
            filter { eq("user_id", userId) }
            order("is_overdue", Order.DESCENDING)
            order("balance", Order.DESCENDING)
        }.decodeList()

    /** DayJournalViewModel / FinancialHealthView / BudgetPlanContext: sin orden. */
    suspend fun fetchAllUnordered(userId: String): List<Debt> =
        db.from(TABLE).select { filter { eq("user_id", userId) } }.decodeList()

    /** SurplusAdviceService: las activas, la de mayor interes primero. Si falla, vacio. */
    suspend fun fetchActiveByInterest(userId: String): List<Debt> = runCatching {
        db.from(TABLE).select {
            filter {
                eq("user_id", userId)
                eq("status", DebtStatus.ACTIVE.raw)
            }
            order("interest_rate_monthly", Order.DESCENDING)
        }.decodeList<Debt>()
    }.getOrDefault(emptyList())

    /** Cupo total de una tarjeta. */
    suspend fun setCreditLimit(debtId: String, limit: BigDecimal) {
        db.from(TABLE).update(buildJsonObject { putMoney("credit_limit", limit) }) { filter { eq("id", debtId) } }
    }

    /** Dia del mes en que vence. */
    suspend fun setPaymentDay(debtId: String, day: Int) {
        db.from(TABLE).update(buildJsonObject { put("payment_day", day) }) { filter { eq("id", debtId) } }
    }

    /**
     * Editar una deuda. Los opcionales viajan como null explicito para
     * poder borrarlos. Estado: pagada si el saldo llega a 0; activa si
     * estaba pagada y vuelve a deber; si no, el que tenia.
     */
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
    ): Debt {
        val status = when {
            balance.signum() <= 0 -> DebtStatus.PAID_OFF.raw
            debt.status == DebtStatus.PAID_OFF -> DebtStatus.ACTIVE.raw
            else -> debt.status.raw
        }
        return db.from(TABLE).update(buildJsonObject {
            put("creditor", creditor)
            putMoney("balance", balance)
            putMoney("credit_limit", creditLimit)
            putMoney("interest_rate_monthly", interestRateMonthly)
            putMoney("minimum_payment", minimumPayment)
            if (paymentDay == null) put("payment_day", JsonNull) else put("payment_day", paymentDay)
            if (statementDay == null) put("statement_day", JsonNull) else put("statement_day", statementDay)
            if (dueDate == null) put("due_date", JsonNull) else put("due_date", dueDate)
            put("is_overdue", isOverdue)
            put("status", status)
        }) {
            filter { eq("id", debt.id) }
            select()
            single()
        }.decodeAs()
    }

    suspend fun add(new: NewDebt): Debt =
        db.from(TABLE).insert(new) {
            select()
            single()
        }.decodeAs()

    /** AddAccountView / OnboardingViewModel: inserta sin pedir la fila de vuelta. */
    suspend fun insert(new: NewDebt) {
        db.from(TABLE).insert(new)
    }

    suspend fun delete(debtId: String) {
        db.from(TABLE).delete { filter { eq("id", debtId) } }
    }
}
