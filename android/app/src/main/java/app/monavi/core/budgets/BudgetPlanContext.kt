package app.monavi.core.budgets

import app.monavi.core.KeyValueStore
import app.monavi.core.MonAviStores
import app.monavi.core.insights.FinancialHealthInputs
import app.monavi.core.sumDecimal
import app.monavi.data.model.Account
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.model.TransactionCategory
import java.math.BigDecimal
import java.time.Instant
import java.util.Locale

// Port de MonAvi/Features/Budgets/BudgetPlanContext.swift (sin la carga de red)

/**
 * Lo que necesita el presupuesto recomendado y sus consejos: el ingreso del
 * mes, los pagos fijos por categoria y los minimos de deudas. El ingreso que
 * la persona confirmo manda sobre el calculado (se guarda en el telefono).
 */
data class BudgetPlanContext(
    val income: BigDecimal,
    val fixedByCategory: Map<String, BigDecimal>,
    val debtMinimums: BigDecimal,
    /** Deudas sin pago minimo anotado (se estima en 3% del saldo). */
    val debtsWithoutMinimum: Int = 0,
) {
    companion object {
        val empty = BudgetPlanContext(BigDecimal.ZERO, emptyMap(), BigDecimal.ZERO)

        /** Misma llave que iOS (UUID en mayusculas). */
        private fun incomeKey(userId: String): String = "monavi.budgetPlanIncome.${userId.uppercase(Locale.ROOT)}"

        fun saveIncome(income: BigDecimal, userId: String, store: KeyValueStore = MonAviStores.standard) {
            store.putString(incomeKey(userId), income.stripTrailingZeros().toPlainString())
        }

        fun savedIncome(userId: String, store: KeyValueStore = MonAviStores.standard): BigDecimal? =
            store.getString(incomeKey(userId))?.toBigDecimalOrNull()

        /**
         * La parte pura de `load`: con lo ya traido de la base (recurrentes,
         * deudas, cuentas y movimientos de ~92 dias) y el ingreso guardado.
         */
        fun build(
            recurring: List<RecurringTransaction>,
            debts: List<Debt>,
            accounts: List<Account>,
            transactions: List<FinanceTransaction>,
            savedIncome: BigDecimal?,
            now: Instant = Instant.now(),
        ): BudgetPlanContext {
            val active = recurring.filter { it.active }
            // Ingreso: el fijo que anoto; si no tiene, el promedio real.
            val fixedIncome = active.filter { it.movementType.isInflow }.map { FinancialHealthInputs.monthly(it) }.sumDecimal()
            val realIncome = FinancialHealthInputs.realAverages(transactions, accounts.minOfOrNull { it.createdAt }, now)?.income
                ?: BigDecimal.ZERO
            val computed = if (fixedIncome.signum() > 0) fixedIncome else realIncome

            val fixed = LinkedHashMap<String, BigDecimal>()
            // Solo gastos: inversiones y transferencias no se presupuestan.
            for (item in active) {
                if (item.movementType != MovementType.GASTO) continue
                val key = item.category ?: TransactionCategory.OTHER.raw
                fixed[key] = (fixed[key] ?: BigDecimal.ZERO) + FinancialHealthInputs.monthly(item)
            }
            val activeDebts = debts.filter { it.status != DebtStatus.PAID_OFF && it.balance.signum() > 0 }
            val minimums = activeDebts.map { it.estimatedMinimum }.sumDecimal()
            return BudgetPlanContext(
                income = if (savedIncome != null && savedIncome.signum() > 0) savedIncome else computed,
                fixedByCategory = fixed,
                debtMinimums = minimums,
                debtsWithoutMinimum = activeDebts.count { (it.minimumPayment ?: BigDecimal.ZERO).signum() <= 0 },
            )
        }
    }
}
