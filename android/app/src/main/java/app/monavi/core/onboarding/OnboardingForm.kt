package app.monavi.core.onboarding

import app.monavi.core.AppCountry
import app.monavi.core.CreditCardMath
import app.monavi.core.FinancialSnapshot
import app.monavi.core.InterestPeriod
import app.monavi.core.L
import app.monavi.core.budgets.BudgetRecommender
import app.monavi.core.dividedBy
import app.monavi.core.roundedTo
import app.monavi.core.savings.GoalPlanner
import app.monavi.core.sumDecimal
import app.monavi.core.times
import app.monavi.core.trimSwift
import app.monavi.data.model.AccountType
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewRecurringTransaction
import app.monavi.data.model.RecurrenceFrequency
import app.monavi.data.model.TransactionCategory
import java.math.BigDecimal
import java.util.UUID

// Port de las partes puras de MonAvi/Features/Onboarding/OnboardingViewModel.swift
// y OnboardingDrafts.swift (sin red ni vistas).

/** Otra cuenta ademas de la principal (otro banco, efectivo, ahorros). */
data class AccountDraft(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "",
    var balanceText: String = "",
    var type: AccountType = AccountType.CASH,
) {
    companion object {
        /** Tipos que se ofrecen al empezar. */
        val types: List<AccountType> = listOf(AccountType.CHECKING, AccountType.CASH, AccountType.SAVINGS)
    }
}

/** Cuenta fija comun (luz, alquiler, agua...) que el usuario activa y le pone monto/dia. */
data class CommonBillDraft(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    var category: TransactionCategory,
    var isEnabled: Boolean = false,
    var amountText: String = "",
    var dayOfMonth: Int = 1,
) {
    companion object {
        fun defaults(): MutableList<CommonBillDraft> = mutableListOf(
            CommonBillDraft(name = L("Luz"), category = TransactionCategory.UTILITIES),
            CommonBillDraft(name = L("Alquiler / Renta"), category = TransactionCategory.HOUSING),
            CommonBillDraft(name = L("Agua"), category = TransactionCategory.UTILITIES),
            CommonBillDraft(name = L("Teléfono"), category = TransactionCategory.UTILITIES),
            CommonBillDraft(name = "Internet", category = TransactionCategory.UTILITIES),
        )
    }
}

/** Suscripciones u otras cuentas fijas que el usuario agrega el mismo. */
data class CustomFixedItemDraft(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "",
    var amountText: String = "",
    var dayOfMonth: Int = 1,
)

/** Deuda que el usuario agrega en el paso de deudas. */
data class DebtDraft(
    val id: String = UUID.randomUUID().toString(),
    var creditor: String = "",
    var balanceText: String = "",
    /** Cupo total, solo para tarjetas de credito. */
    var creditLimitText: String = "",
    /** Dia del mes en que vence el pago ("" = no lo sabe). */
    var paymentDayText: String = "",
    var interestRateText: String = "",
    /** La tasa se escribe como la da el banco: al año (lo normal) o al mes. */
    var interestPeriod: InterestPeriod = InterestPeriod.ANNUAL,
    var minimumPaymentText: String = "",
    var isOverdue: Boolean = false,
)

/** Un presupuesto mensual por categoria ("" = sin presupuesto ahi). */
data class BudgetDraft(
    val id: String = UUID.randomUUID().toString(),
    /** Nombre de la categoria; si no coincide con una fija, al guardar se crea como propia. */
    var name: String,
    var emoji: String,
    var limitText: String = "",
) {
    val trimmedName: String get() = name.trimSwift().take(40)

    /** La categoria fija con ese nombre, o null si es propia. */
    val builtIn: TransactionCategory?
        get() = TransactionCategory.fromRaw(trimmedName)
            ?: TransactionCategory.entries.firstOrNull { it.displayName.equals(trimmedName, ignoreCase = true) }

    companion object {
        fun of(category: TransactionCategory): BudgetDraft = BudgetDraft(name = category.displayName, emoji = category.emoji)

        fun custom(name: String = "", emoji: String = "🏷️"): BudgetDraft = BudgetDraft(name = name, emoji = emoji)

        /** Las categorias donde mas se suele gastar dia a dia. */
        fun defaults(): MutableList<BudgetDraft> = listOf(
            TransactionCategory.FOOD, TransactionCategory.GROCERIES, TransactionCategory.TRANSPORT,
            TransactionCategory.GOING_OUT, TransactionCategory.SHOPPING, TransactionCategory.ENTERTAINMENT,
        ).map { of(it) }.toMutableList()

        /** Categorias fijas de gasto que se pueden agregar al presupuesto. */
        val addable: List<TransactionCategory> = listOf(
            TransactionCategory.FOOD, TransactionCategory.GROCERIES, TransactionCategory.TRANSPORT,
            TransactionCategory.GOING_OUT, TransactionCategory.SHOPPING, TransactionCategory.ENTERTAINMENT,
            TransactionCategory.HOUSING, TransactionCategory.UTILITIES, TransactionCategory.CLOTHING,
            TransactionCategory.SUBSCRIPTIONS, TransactionCategory.HEALTH, TransactionCategory.EDUCATION,
            TransactionCategory.PETS, TransactionCategory.GIFTS, TransactionCategory.TRAVEL, TransactionCategory.OTHER,
        )
    }
}

/** Una meta de texto libre (corto o largo plazo) y, opcional, su monto (1.1.5). */
data class GoalDraft(
    val id: String = UUID.randomUUID().toString(),
    var text: String = "",
    var amountText: String = "",
)

/** "¿Cada cuánto te pagan?". Quincenal se guarda como dos recurrentes mensuales. */
enum class PayFrequency(val raw: String) {
    MONTHLY("monthly"), BIWEEKLY("biweekly"), WEEKLY("weekly"), DAILY("daily");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            MONTHLY -> L("Mensual")
            BIWEEKLY -> L("Quincenal")
            WEEKLY -> L("Semanal")
            DAILY -> L("Diario")
        }

    val amountPlaceholder: String
        get() = when (this) {
            MONTHLY -> L("¿Cuánto te pagan al mes?")
            BIWEEKLY -> L("¿Cuánto te pagan cada quincena?")
            WEEKLY -> L("¿Cuánto te pagan cada semana?")
            DAILY -> L("¿Cuánto ganas por día, más o menos?")
        }
}

/**
 * Las respuestas del onboarding y lo que se calcula con ellas (el estado del
 * `OnboardingViewModel` de iOS sin la parte de red).
 */
class OnboardingForm {
    var country: AppCountry = AppCountry.current
    var accountBalanceText = ""
    var extraAccounts: MutableList<AccountDraft> = mutableListOf()
    val namedExtraAccounts: List<AccountDraft> get() = extraAccounts.filter { it.name.trimSwift().isNotEmpty() }

    var hasFixedIncome = false
    var fixedIncomeFrequency = PayFrequency.MONTHLY
    var fixedIncomeAmountText = ""
    var fixedIncomeDay = 15
    var fixedIncomeSecondDay = 30
    var fixedIncomeWeekday = 6

    var hasVariableIncome = false
    var commonBills: MutableList<CommonBillDraft> = CommonBillDraft.defaults()
    var subscriptions: MutableList<CustomFixedItemDraft> = mutableListOf()
    var otherFixedItems: MutableList<CustomFixedItemDraft> = mutableListOf()
    var debts: MutableList<DebtDraft> = mutableListOf()
    var budgets: MutableList<BudgetDraft> = BudgetDraft.defaults()

    var hasSavings = false
    var savingsAmountText = ""

    var shortTermGoals: MutableList<GoalDraft> = mutableListOf(GoalDraft())
    var longTermGoals: MutableList<GoalDraft> = mutableListOf(GoalDraft())

    /** Ingreso fijo llevado a un mes: quincenal x2, semanal x52/12, diario x22 dias habiles. */
    val monthlyFixedIncome: BigDecimal
        get() {
            if (!hasFixedIncome) return BigDecimal.ZERO
            val amount = amount(fixedIncomeAmountText) ?: return BigDecimal.ZERO
            if (amount.signum() <= 0) return BigDecimal.ZERO
            return when (fixedIncomeFrequency) {
                PayFrequency.MONTHLY -> amount
                PayFrequency.BIWEEKLY -> if (fixedIncomeDay == fixedIncomeSecondDay) amount else amount * 2
                PayFrequency.WEEKLY -> (amount * 52).dividedBy(12).roundedTo(2)
                PayFrequency.DAILY -> amount * 22
            }
        }

    /**
     * «Usar el recomendado» (1.1.2): llena los presupuestos con el metodo
     * recomendado sobre el ingreso fijo, respetando pagos fijos y minimos.
     */
    fun fillRecommendedBudgets() {
        val fixed = LinkedHashMap<String, BigDecimal>()
        fun add(key: String, value: BigDecimal) { fixed[key] = (fixed[key] ?: BigDecimal.ZERO) + value }
        for (bill in commonBills) if (bill.isEnabled) amount(bill.amountText)?.let { add(bill.category.raw, it) }
        for (item in subscriptions) if (item.name.isNotEmpty()) amount(item.amountText)?.let { add(TransactionCategory.SUBSCRIPTIONS.raw, it) }
        for (item in otherFixedItems) if (item.name.isNotEmpty()) amount(item.amountText)?.let { add(TransactionCategory.OTHER.raw, it) }
        // Sin minimo escrito, el 3 % del saldo.
        val minimums = debts.mapNotNull { debt ->
            val minimum = amount(debt.minimumPaymentText)
            if (minimum != null && minimum.signum() > 0) minimum
            else amount(debt.balanceText)?.let { (it * 3).dividedBy(100).roundedTo(0) }
        }.sumDecimal()
        val recommendation = BudgetRecommender.recommend(
            income = monthlyFixedIncome,
            fixedByCategory = fixed,
            debtMinimums = minimums,
            wholeUnit = if (country == AppCountry.COLOMBIA) BigDecimal(10_000) else BigDecimal(5),
        )
        for (budget in budgets) {
            val category = budget.builtIn ?: continue
            val line = recommendation.lines.firstOrNull { it.id == category.raw }
            if (line == null || line.amount.signum() <= 0) {
                // Esa categoria no entra este mes (se recorto): sin monto.
                budget.limitText = ""
                continue
            }
            budget.limitText = line.amount.roundedTo(2).stripTrailingZeros().toPlainString()
        }
    }

    val monthlyFixedExpenses: BigDecimal
        get() {
            val bills = commonBills.filter { it.isEnabled }.mapNotNull { amount(it.amountText) }
            val others = (subscriptions + otherFixedItems).filter { it.name.isNotEmpty() }.mapNotNull { amount(it.amountText) }
            return (bills + others).filter { it.signum() > 0 }.sumDecimal()
        }

    /** "Tu foto financiera" con todo lo que contesto, para el ultimo paso. */
    val snapshot: FinancialSnapshot
        get() = FinancialSnapshot(
            monthlyIncome = monthlyFixedIncome,
            fixedExpenses = monthlyFixedExpenses,
            debts = debts.filter { it.creditor.isNotEmpty() }.mapNotNull { debt ->
                val balance = amount(debt.balanceText) ?: return@mapNotNull null
                if (balance.signum() <= 0) return@mapNotNull null
                FinancialSnapshot.DebtInput(
                    name = debt.creditor,
                    balance = balance,
                    creditLimit = amount(debt.creditLimitText),
                    minimumPayment = amount(debt.minimumPaymentText),
                    monthlyRate = CreditCardMath.monthlyRate(debt.interestRateText, debt.interestPeriod),
                    isOverdue = debt.isOverdue,
                )
            },
            cash = maxOf(amount(accountBalanceText) ?: BigDecimal.ZERO, BigDecimal.ZERO) +
                namedExtraAccounts.filter { it.type != AccountType.SAVINGS }
                    .map { maxOf(amount(it.balanceText) ?: BigDecimal.ZERO, BigDecimal.ZERO) }.sumDecimal(),
            savings = if (hasSavings) maxOf(amount(savingsAmountText) ?: BigDecimal.ZERO, BigDecimal.ZERO) else BigDecimal.ZERO,
            firstGoal = shortTermGoals.map { it.text.trim(' ', '\t') }.firstOrNull { it.isNotEmpty() },
            hasVariableIncome = hasVariableIncome,
        )

    /**
     * Plan de cada meta con monto (1.1.5): primero las de corto plazo (1 año)
     * y despues las de largo plazo (5 años), repartiendo lo que alcanza.
     */
    val goalPlans: Map<String, GoalPlanner.Plan>
        get() {
            val drafts = shortTermGoals.map { it to 12 } + longTermGoals.map { it to 60 }
            val valid = drafts.mapNotNull { (draft, months) ->
                val target = amount(draft.amountText) ?: return@mapNotNull null
                if (target.signum() <= 0) return@mapNotNull null
                draft.id to GoalPlanner.Request(target = target, preferredMonths = months)
            }
            if (valid.isEmpty()) return emptyMap()
            val plans = GoalPlanner.plan(valid.map { it.second }, snapshot)
            val result = LinkedHashMap<String, GoalPlanner.Plan>()
            valid.map { it.first }.zip(plans).forEach { (id, plan) -> result.putIfAbsent(id, plan) }
            return result
        }

    /**
     * El salario segun la frecuencia elegida. Quincenal = dos recurrentes
     * mensuales con el monto de cada quincena.
     */
    fun fixedIncomeRecurrences(userId: String, accountId: String, amount: BigDecimal): List<NewRecurringTransaction> {
        fun income(name: String, day: Int, frequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY, weekday: Int? = null) =
            NewRecurringTransaction(
                userId = userId,
                accountId = accountId,
                name = name,
                amount = amount,
                movementType = MovementType.INGRESO,
                category = TransactionCategory.INCOME.raw,
                dayOfMonth = minOf(maxOf(day, 1), 31),
                frequency = frequency,
                weekday = weekday,
            )

        return when (fixedIncomeFrequency) {
            PayFrequency.MONTHLY -> listOf(income(L("Salario / ingreso fijo"), fixedIncomeDay))
            PayFrequency.BIWEEKLY -> {
                val days = listOf(fixedIncomeDay, fixedIncomeSecondDay).map { minOf(maxOf(it, 1), 31) }
                val first = days.minOrNull() ?: 15
                val second = days.maxOrNull() ?: 30
                // Mismo dia dos veces no es quincenal: una sola fila mensual.
                if (first == second) listOf(income(L("Salario / ingreso fijo"), first))
                else listOf(income(L("Salario (1ra quincena)"), first), income(L("Salario (2da quincena)"), second))
            }
            PayFrequency.WEEKLY -> listOf(
                income(L("Salario semanal"), 1, RecurrenceFrequency.WEEKLY, minOf(maxOf(fixedIncomeWeekday, 1), 7))
            )
            PayFrequency.DAILY -> listOf(income(L("Ingreso diario"), 1, RecurrenceFrequency.DAILY))
        }
    }

    companion object {
        /** Monto escrito ("$" y espacios fuera) con el formato del pais actual. */
        fun amount(text: String): BigDecimal? = AppCountry.parseAmount(text.replace("$", "").trim(' ', '\t'))
    }
}
