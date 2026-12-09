package app.monavi.features.onboarding

import app.monavi.core.FinancialSnapshot
import app.monavi.core.savings.GoalPlanner
import app.monavi.core.CreditCardMath
import app.monavi.core.budgets.BudgetRecommender
import app.monavi.core.AppCountry
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import app.monavi.data.model.AccountType
import app.monavi.data.model.BudgetPeriod
import app.monavi.data.model.MaritalStatus
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewAccount
import app.monavi.data.model.NewBudget
import app.monavi.data.model.NewDebt
import app.monavi.data.model.NewRecurringTransaction
import app.monavi.data.model.NewSavingsGoal
import app.monavi.data.model.OnboardingProfileUpdate
import app.monavi.data.model.ProfileGender
import app.monavi.data.model.RecurrenceFrequency
import app.monavi.data.model.RiskTolerance
import app.monavi.data.model.SavingsAvailability
import app.monavi.data.model.SavingsGoalDateFormat
import app.monavi.data.model.TransactionCategory
import app.monavi.data.model.UserCategoryKind
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.BudgetsRepository
import app.monavi.data.repo.DebtsRepository
import app.monavi.data.repo.ProfileRepository
import app.monavi.data.repo.RecurringRepository
import app.monavi.data.repo.SavingsRepository
import app.monavi.data.repo.UserCategoriesRepository
import kotlinx.coroutines.CancellationException
import java.util.Locale
import java.time.ZoneId
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import app.monavi.core.i18n.tr

/** Lo que el onboarding escribe al terminar (los repositorios de data/). */
interface OnboardingBackend {
    /** Crea la cuenta y devuelve su id. */
    suspend fun addAccount(new: NewAccount): String
    suspend fun addRecurring(new: NewRecurringTransaction)
    suspend fun insertDebt(new: NewDebt)
    suspend fun customCategoryNames(): List<String>
    suspend fun addCustomCategory(name: String, emoji: String)
    suspend fun insertBudget(new: NewBudget)
    suspend fun completeOnboarding(userId: String, update: OnboardingProfileUpdate)
    suspend fun insertSavingsGoal(new: NewSavingsGoal)
}

object RepositoryOnboardingBackend : OnboardingBackend {
    override suspend fun addAccount(new: NewAccount): String = AccountsRepository.add(new).id
    override suspend fun addRecurring(new: NewRecurringTransaction) { RecurringRepository.add(new) }
    override suspend fun insertDebt(new: NewDebt) = DebtsRepository.insert(new)
    override suspend fun customCategoryNames(): List<String> = UserCategoriesRepository.fetchAll().map { it.name }
    override suspend fun addCustomCategory(name: String, emoji: String) {
        UserCategoriesRepository.add(name, emoji, UserCategoryKind.GASTO)
    }
    override suspend fun insertBudget(new: NewBudget) = BudgetsRepository.insert(new)
    override suspend fun completeOnboarding(userId: String, update: OnboardingProfileUpdate) =
        ProfileRepository.completeOnboarding(userId, update)
    override suspend fun insertSavingsGoal(new: NewSavingsGoal) = SavingsRepository.insert(new)
}

/**
 * El "estudio financiero" al entrar por primera vez (OnboardingViewModel.swift):
 * junta todo y al terminar crea cuentas, recurrentes, deudas, presupuestos,
 * metas y el perfil de una vez.
 */
class OnboardingViewModel(
    private val backend: OnboardingBackend = RepositoryOnboardingBackend,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {
    // Paso 1: datos personales
    var fullName by mutableStateOf("")
    var country by mutableStateOf(AppCountry.suggested(Locale.getDefault().country))

    // Panorama personal
    var ageText by mutableStateOf("")
    var maritalStatus by mutableStateOf<MaritalStatus?>(null)
    var gender by mutableStateOf<ProfileGender?>(null)
    var dependentsCountText by mutableStateOf("")
    var occupation by mutableStateOf("")

    // Cuenta principal
    var accountName by mutableStateOf(tr("Cuenta principal"))
    var accountBalanceText by mutableStateOf("")
    val extraAccounts = mutableStateListOf<AccountDraft>()
    val namedExtraAccounts: List<AccountDraft> get() = extraAccounts.filter { it.name.isNotBlank() }

    // Ingreso fijo
    var hasFixedIncome by mutableStateOf(false)
    var fixedIncomeFrequency by mutableStateOf(PayFrequency.MONTHLY)
    var fixedIncomeAmountText by mutableStateOf("")
    var fixedIncomeDay by mutableIntStateOf(15)
    var fixedIncomeSecondDay by mutableIntStateOf(30)

    /** 1 = domingo … 7 = sábado. Viernes por defecto. */
    var fixedIncomeWeekday by mutableIntStateOf(6)

    // Ingresos variables
    var hasVariableIncome by mutableStateOf(false)
    var variableIncomeNotes by mutableStateOf("")

    val commonBills = mutableStateListOf<CommonBillDraft>().apply { addAll(CommonBillDraft.defaults()) }
    val subscriptions = mutableStateListOf<CustomFixedItemDraft>()
    val otherFixedItems = mutableStateListOf<CustomFixedItemDraft>()
    val debts = mutableStateListOf<DebtDraft>()
    val budgets = mutableStateListOf<BudgetDraft>().apply { addAll(BudgetDraft.defaults()) }

    // Ahorros
    var hasSavings by mutableStateOf(false)
    var savingsAmountText by mutableStateOf("")
    var savingsNote by mutableStateOf("")
    var savingsLocked by mutableStateOf(false)
    var savingsAvailableOn by mutableStateOf(SavingsAvailability.suggestedDate())

    var riskTolerance by mutableStateOf<RiskTolerance?>(null)
    val shortTermGoals = mutableStateListOf(GoalDraft())
    val longTermGoals = mutableStateListOf(GoalDraft())

    var isSaving by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    /** Ingreso fijo llevado a un mes: quincenal x2, semanal x52/12, diario x22. */
    val monthlyFixedIncome: BigDecimal
        get() {
            if (!hasFixedIncome) return BigDecimal.ZERO
            val amount = amount(fixedIncomeAmountText) ?: return BigDecimal.ZERO
            if (amount.signum() <= 0) return BigDecimal.ZERO
            return when (fixedIncomeFrequency) {
                PayFrequency.MONTHLY -> amount
                PayFrequency.BIWEEKLY -> if (fixedIncomeDay == fixedIncomeSecondDay) amount else amount.mul(2)
                PayFrequency.WEEKLY -> amount.mul(52).dv(12).roundedTo(2)
                PayFrequency.DAILY -> amount.mul(22)
            }
        }

    /** «Usar el recomendado» (1.1.2). */
    fun fillRecommendedBudgets() {
        val fixed = mutableMapOf<String, BigDecimal>()
        fun add(key: String, value: BigDecimal) { fixed[key] = (fixed[key] ?: BigDecimal.ZERO) + value }
        commonBills.filter { it.isEnabled }.forEach { bill -> amount(bill.amountText)?.let { add(bill.category.raw, it) } }
        subscriptions.filter { it.name.isNotEmpty() }.forEach { item -> amount(item.amountText)?.let { add(TransactionCategory.SUBSCRIPTIONS.raw, it) } }
        otherFixedItems.filter { it.name.isNotEmpty() }.forEach { item -> amount(item.amountText)?.let { add(TransactionCategory.OTHER.raw, it) } }
        // Sin mínimo escrito, el 3 % del saldo.
        val minimums = debts.mapNotNull { debt ->
            val minimum = amount(debt.minimumPaymentText)
            if (minimum != null && minimum.signum() > 0) minimum else amount(debt.balanceText)?.mul(3)?.dv(100)?.roundedTo(0)
        }.fold(BigDecimal.ZERO) { a, b -> a + b }
        val recommendation = BudgetRecommender.recommend(
            income = monthlyFixedIncome,
            fixedByCategory = fixed,
            debtMinimums = minimums,
            wholeUnit = if (country == AppCountry.COLOMBIA) BigDecimal(10_000) else BigDecimal(5),
        )
        for (budget in budgets) {
            val category = budget.builtIn ?: continue
            val line = recommendation.lines.firstOrNull { it.id == category.raw }
            budget.limitText = if (line == null || line.amount.signum() <= 0) "" else line.amount.roundedTo(2).stripTrailingZeros().toPlainString()
        }
    }

    val monthlyFixedExpenses: BigDecimal
        get() {
            val bills = commonBills.filter { it.isEnabled }.mapNotNull { amount(it.amountText) }
            val others = (subscriptions + otherFixedItems).filter { it.name.isNotEmpty() }.mapNotNull { amount(it.amountText) }
            return (bills + others).filter { it.signum() > 0 }.fold(BigDecimal.ZERO) { a, b -> a + b }
        }

    /** "Tu foto financiera" con todo lo que contestó. */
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
                    .fold(BigDecimal.ZERO) { acc, a -> acc + maxOf(amount(a.balanceText) ?: BigDecimal.ZERO, BigDecimal.ZERO) },
            savings = if (hasSavings) maxOf(amount(savingsAmountText) ?: BigDecimal.ZERO, BigDecimal.ZERO) else BigDecimal.ZERO,
            firstGoal = shortTermGoals.map { it.text.trim() }.firstOrNull { it.isNotEmpty() },
            hasVariableIncome = hasVariableIncome,
        )

    /** Plan de cada meta con monto: primero corto plazo (1 año), luego largo (5 años). */
    internal val goalPlans: Map<String, GoalPlanner.Plan>
        get() {
            val drafts = shortTermGoals.map { it to 12 } + longTermGoals.map { it to 60 }
            val valid = drafts.mapNotNull { (draft, months) ->
                val target = amount(draft.amountText) ?: return@mapNotNull null
                if (target.signum() <= 0) null else draft.id to GoalPlanner.Request(target, months)
            }
            if (valid.isEmpty()) return emptyMap()
            val plans = GoalPlanner.plan(valid.map { it.second }, snapshot)
            return valid.map { it.first }.zip(plans).toMap()
        }

    /** Pista bajo cada meta: cuánto apartar y cuándo llega. */
    fun goalMonthlyHint(goal: GoalDraft): String? {
        val plan = goalPlans[goal.id] ?: return null
        return GoalPlanner.text(plan, today().atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()) + " " + tr("La creamos en tus metas de ahorro.")
    }

    /** El salario según la frecuencia. Quincenal = dos recurrentes mensuales. */
    fun fixedIncomeRecurrences(userId: String, accountId: String, amount: BigDecimal): List<NewRecurringTransaction> {
        fun income(name: String, day: Int, frequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY, weekday: Int? = null) =
            NewRecurringTransaction(
                userId = userId,
                accountId = accountId,
                name = name,
                amount = amount,
                movementType = MovementType.INGRESO,
                category = TransactionCategory.INCOME.raw,
                dayOfMonth = day.coerceIn(1, 31),
                frequency = frequency,
                weekday = weekday,
            )
        return when (fixedIncomeFrequency) {
            PayFrequency.MONTHLY -> listOf(income(tr("Salario / ingreso fijo"), fixedIncomeDay))
            PayFrequency.BIWEEKLY -> {
                val days = listOf(fixedIncomeDay, fixedIncomeSecondDay).map { it.coerceIn(1, 31) }
                val first = days.min()
                val second = days.max()
                // Mismo día dos veces no es quincenal: una sola fila mensual.
                if (first == second) {
                    listOf(income(tr("Salario / ingreso fijo"), first))
                } else {
                    listOf(income(tr("Salario (1ra quincena)"), first), income(tr("Salario (2da quincena)"), second))
                }
            }
            PayFrequency.WEEKLY -> listOf(income(tr("Salario semanal"), 1, RecurrenceFrequency.WEEKLY, fixedIncomeWeekday.coerceIn(1, 7)))
            PayFrequency.DAILY -> listOf(income(tr("Ingreso diario"), 1, RecurrenceFrequency.DAILY))
        }
    }

    /** Texto del último paso ("Al tocar Terminar creamos…"). */
    val finishExplanation: String
        get() {
            val accounts = (if (namedExtraAccounts.isEmpty()) "" else tr(", tus otras cuentas")) + (if (hasSavings) tr(" y tu cuenta de ahorros") else "")
            val budgetsText = if (budgets.any { (amount(it.limitText) ?: BigDecimal.ZERO).signum() > 0 }) tr(", además de tus presupuestos del mes") else ""
            return tr("Al tocar Terminar creamos tu cuenta \"%@\"%@, y anotamos tus pagos fijos para recordártelos%@.", accountName, accounts, budgetsText)
        }

    suspend fun finish(userId: String): Boolean {
        isSaving = true
        try {
            val currency = AppCountry.current.currencyCode
            val accountId = backend.addAccount(
                NewAccount(
                    userId = userId,
                    name = accountName.ifEmpty { tr("Cuenta principal") },
                    type = AccountType.CHECKING,
                    balance = amount(accountBalanceText) ?: BigDecimal.ZERO,
                    currency = currency,
                ),
            )
            if (accountId.isEmpty()) {
                errorMessage = tr("No se pudo crear tu cuenta principal.")
                return false
            }
            for (extra in namedExtraAccounts) {
                backend.addAccount(
                    NewAccount(
                        userId = userId,
                        name = extra.name.trim().take(40),
                        type = extra.type,
                        balance = amount(extra.balanceText) ?: BigDecimal.ZERO,
                        currency = currency,
                    ),
                )
            }
            val fixedAmount = AppCountry.parseAmount(fixedIncomeAmountText)
            if (hasFixedIncome && fixedAmount != null && fixedAmount.signum() > 0) {
                fixedIncomeRecurrences(userId, accountId, fixedAmount).forEach { backend.addRecurring(it) }
            }
            for (bill in commonBills.filter { it.isEnabled }) {
                val value = AppCountry.parseAmount(bill.amountText) ?: continue
                if (value.signum() <= 0) continue
                backend.addRecurring(
                    NewRecurringTransaction(userId, accountId, bill.name, value, MovementType.GASTO, bill.category.raw, bill.dayOfMonth),
                )
            }
            for ((items, category) in listOf(subscriptions to TransactionCategory.SUBSCRIPTIONS, otherFixedItems to TransactionCategory.OTHER)) {
                for (item in items) {
                    if (item.name.isEmpty()) continue
                    val value = AppCountry.parseAmount(item.amountText) ?: continue
                    if (value.signum() <= 0) continue
                    backend.addRecurring(
                        NewRecurringTransaction(userId, accountId, item.name, value, MovementType.GASTO, category.raw, item.dayOfMonth),
                    )
                }
            }
            for (debt in debts.filter { it.creditor.isNotEmpty() }) {
                val balance = AppCountry.parseAmount(debt.balanceText) ?: continue
                backend.insertDebt(
                    NewDebt(
                        userId = userId,
                        creditor = debt.creditor,
                        balance = balance,
                        creditLimit = amount(debt.creditLimitText)?.takeIf { it.signum() > 0 },
                        interestRateMonthly = CreditCardMath.monthlyRate(debt.interestRateText, debt.interestPeriod),
                        minimumPayment = AppCountry.parseAmount(debt.minimumPaymentText),
                        dueDate = null,
                        isOverdue = debt.isOverdue,
                        paymentDay = debt.paymentDayText.filter { it.isDigit() }.toIntOrNull()?.takeIf { it in 1..31 },
                    ),
                )
            }
            val savingsAmount = AppCountry.parseAmount(savingsAmountText)
            if (hasSavings && savingsAmount != null && savingsAmount.signum() > 0) {
                backend.addAccount(
                    NewAccount(
                        userId = userId,
                        name = if (savingsNote.isEmpty()) tr("Ahorros") else savingsNote.take(40),
                        type = AccountType.SAVINGS,
                        balance = savingsAmount,
                        currency = currency,
                        availableOn = if (savingsLocked) SavingsAvailability.string(savingsAvailableOn) else null,
                    ),
                )
            }
            // Presupuestos: una categoría con nombre propio se crea como categoría del usuario.
            val existingCustom = runCatching { backend.customCategoryNames() }.getOrDefault(emptyList()).map { it.lowercase() }.toSet()
            val createdCustom = mutableSetOf<String>()
            for (budget in budgets) {
                val name = budget.trimmedName
                val limit = amount(budget.limitText)
                if (name.isEmpty() || limit == null || limit.signum() <= 0) continue
                val key = name.lowercase()
                if (budget.builtIn == null && key !in existingCustom && key !in createdCustom) {
                    if (runCatching { backend.addCustomCategory(name, budget.emoji) }.isSuccess) createdCustom += key
                }
                runCatching {
                    backend.insertBudget(NewBudget(userId, budget.builtIn?.raw ?: name, BudgetPeriod.MONTHLY, limit))
                }
            }
            val shortTexts = shortTermGoals.map { it.text.trim() }.filter { it.isNotEmpty() }
            val longTexts = longTermGoals.map { it.text.trim() }.filter { it.isNotEmpty() }
            backend.completeOnboarding(
                userId,
                OnboardingProfileUpdate(
                    fullName = fullName.ifEmpty { null },
                    country = country.raw,
                    hasVariableIncome = hasVariableIncome,
                    variableIncomeNotes = if (hasVariableIncome && variableIncomeNotes.isNotEmpty()) variableIncomeNotes else null,
                    age = ageText.toIntOrNull(),
                    maritalStatus = maritalStatus?.raw,
                    gender = gender?.raw,
                    dependentsCount = dependentsCountText.toIntOrNull(),
                    occupation = occupation.ifEmpty { null },
                    riskTolerance = riskTolerance?.raw,
                    shortTermGoals = shortTexts.ifEmpty { null },
                    longTermGoals = longTexts.ifEmpty { null },
                    onboardingCompletedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(),
                ),
            )
            // Metas con monto (1.1.5): con la fecha en que de verdad llega.
            val plans = goalPlans
            for ((drafts, years, emoji) in listOf(Triple(shortTermGoals.toList(), 1, "🎯"), Triple(longTermGoals.toList(), 5, "🏔️"))) {
                for (draft in drafts) {
                    val name = draft.text.trim()
                    val target = amount(draft.amountText)
                    if (name.isEmpty() || target == null || target.signum() <= 0) continue
                    val months = (plans[draft.id]?.months ?: (years * 12)).coerceAtLeast(1)
                    val date = ZonedDateTime.now().plusMonths(months.toLong()).toInstant()
                    runCatching {
                        backend.insertSavingsGoal(NewSavingsGoal(userId, name, emoji, target, SavingsGoalDateFormat.string(date), null))
                    }
                }
            }
            return true
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            errorMessage = tr("No se pudo guardar tu información: %@", error.message ?: error::class.simpleName)
            return false
        } finally {
            isSaving = false
        }
    }

    companion object {
        fun amount(text: String): BigDecimal? = AppCountry.parseAmount(text.replace("$", "").trim())
    }
}
