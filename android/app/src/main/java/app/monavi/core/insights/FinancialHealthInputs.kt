package app.monavi.core.insights

import app.monavi.core.FinancialSnapshot
import app.monavi.core.dividedBy
import app.monavi.core.roundedTo
import app.monavi.core.sumDecimal
import app.monavi.core.swiftRounded
import app.monavi.core.times
import app.monavi.data.model.Account
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.RecurrenceFrequency
import app.monavi.data.model.RecurringTransaction
import java.math.BigDecimal
import java.time.Instant

// Port de FinancialHealthInputs (MonAvi/Features/Insights/FinancialHealthView.swift)

/** Arma la foto financiera desde los datos guardados (logica pura). */
object FinancialHealthInputs {
    data class RealAverages(val income: BigDecimal, val spending: BigDecimal, val months: Int)

    /** Un pago fijo llevado a mes. */
    fun monthly(item: RecurringTransaction): BigDecimal = when (item.frequency) {
        RecurrenceFrequency.MONTHLY -> item.amount
        RecurrenceFrequency.WEEKLY -> (item.amount * 52).dividedBy(12).roundedTo(2)
        RecurrenceFrequency.DAILY -> item.amount * (if (item.movementType.isInflow) 22 else 30)
    }

    /**
     * Promedio mensual REAL de ingresos y gastos con los movimientos de los
     * ultimos 3 meses. Hace falta al menos ~4 semanas de historial. Las
     * transferencias no cuentan como gasto.
     */
    fun realAverages(transactions: List<FinanceTransaction>, historyStart: Instant?, now: Instant = Instant.now()): RealAverages? {
        if (historyStart == null) return null
        val windowStart = maxOf(historyStart, now.minusSeconds(90L * 86_400))
        val days = (now.toEpochMilli() - windowStart.toEpochMilli()) / 1000.0 / 86_400
        if (days < 28) return null
        val months = minOf(maxOf((days / 30).swiftRounded().toInt(), 1), 3)
        val start = now.minusSeconds(months * 30L * 86_400)
        val inWindow = transactions.filter { it.occurredAt >= start && it.occurredAt <= now }
        val income = inWindow.filter { it.movementType == MovementType.INGRESO }.map { it.amount.abs() }.sumDecimal()
        val spending = inWindow.filter { it.movementType == MovementType.GASTO || it.movementType == MovementType.PAGO_PROVEEDOR }
            .map { it.amount.abs() }.sumDecimal()
        return RealAverages(income.dividedBy(months).roundedTo(2), spending.dividedBy(months).roundedTo(2), months)
    }

    fun snapshot(
        recurring: List<RecurringTransaction>,
        debts: List<Debt>,
        accounts: List<Account>,
        transactions: List<FinanceTransaction> = emptyList(),
        firstGoal: String?,
        hasVariableIncome: Boolean,
        now: Instant = Instant.now(),
    ): FinancialSnapshot {
        val real = realAverages(transactions, accounts.minOfOrNull { it.createdAt }, now)
        val active = recurring.filter { it.active }
        val income = active.filter { it.movementType.isInflow }.map { monthly(it) }.sumDecimal()
        val fixed = active.filter { !it.movementType.isInflow }.map { monthly(it) }.sumDecimal()
        val openDebts = debts.filter { it.status != DebtStatus.PAID_OFF && it.balance.signum() > 0 }
        return FinancialSnapshot(
            monthlyIncome = income,
            fixedExpenses = fixed,
            debts = openDebts.map {
                FinancialSnapshot.DebtInput(
                    name = it.creditor,
                    balance = it.balance,
                    creditLimit = it.creditLimit,
                    minimumPayment = it.minimumPayment,
                    monthlyRate = it.interestRateMonthly,
                    isOverdue = it.isOverdue,
                )
            },
            cash = maxOf(accounts.filter { !it.type.isReserve && !it.type.isLiability }.map { it.balance }.sumDecimal(), BigDecimal.ZERO),
            savings = maxOf(accounts.filter { it.type.isReserve }.map { it.balance }.sumDecimal(), BigDecimal.ZERO),
            firstGoal = firstGoal,
            hasVariableIncome = hasVariableIncome,
            realIncome = real?.income,
            realSpending = real?.spending,
            realMonths = real?.months ?: 0,
        )
    }
}
