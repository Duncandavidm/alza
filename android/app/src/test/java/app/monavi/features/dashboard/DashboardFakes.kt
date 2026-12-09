package app.monavi.features.dashboard

import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.AskFinancesResponse
import app.monavi.data.model.Bill
import app.monavi.data.model.BillPriority
import app.monavi.data.model.BillStatus
import app.monavi.data.model.Budget
import app.monavi.data.model.BudgetPeriod
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.IncomeStatus
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewAccount
import app.monavi.data.model.NewDebt
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.ParsedVoiceTransaction
import app.monavi.data.model.PaymentAdviceResponse
import app.monavi.data.model.ProfileHealthBits
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.model.SavingsGoal
import app.monavi.data.model.UserCategory
import app.monavi.data.model.WelcomeMissionClaimResult
import app.monavi.data.model.WelcomeMissionStatus
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

const val USER = "11111111-1111-1111-1111-111111111111"
val T0: Instant = Instant.parse("2026-12-09T15:00:00Z")

fun account(id: String, name: String, type: AccountType = AccountType.CHECKING, balance: String = "100", debtId: String? = null, availableOn: String? = null) =
    Account(id, USER, name, type, BigDecimal(balance), "USD", T0, T0, debtId, availableOn)

fun tx(
    id: String,
    amount: String,
    type: MovementType = if (amount.startsWith("-")) MovementType.GASTO else MovementType.INGRESO,
    category: String? = null,
    description: String? = null,
    accountId: String = "a1",
    at: Instant = T0,
    cufe: String? = null,
) = FinanceTransaction(id, USER, accountId, BigDecimal(amount), type, category, description, emptyList(), occurredAt = at, createdAt = at, invoiceCufe = cufe)

fun debt(id: String, creditor: String, balance: String, limit: String? = null, paymentDay: Int? = null) =
    Debt(id, USER, creditor, BigDecimal(balance), limit?.let(::BigDecimal), isOverdue = false, status = DebtStatus.entries.first(), createdAt = T0, updatedAt = T0, paymentDay = paymentDay)

fun budget(id: String, category: String, limit: String, spent: String) =
    BudgetProgress(Budget(id, USER, category, BudgetPeriod.MONTHLY, BigDecimal(limit), null, T0, T0), BigDecimal(spent))

fun goal(id: String, name: String, emoji: String, target: String, current: String) =
    SavingsGoal(id, USER, name, emoji, BigDecimal(target), "2027-06-30", BigDecimal(current), null, T0, T0)

fun recurring(id: String, name: String, amount: String, day: Int, type: MovementType = MovementType.GASTO) =
    RecurringTransaction(id, USER, "a1", name, BigDecimal(amount), type, null, day, active = true, createdAt = T0, updatedAt = T0)

fun bill(id: String, name: String, amount: String, due: String) =
    Bill(id, USER, "a1", name, BigDecimal(amount), due, null, MovementType.GASTO, BillPriority.entries.first(), BillStatus.entries.first(), null, T0, T0)

/** Backend en memoria para las pruebas y capturas de Hoy (sin Supabase). */
class FakeDashboardBackend : DashboardBackend {
    var day = mutableListOf<FinanceTransaction>()
    var recent = mutableListOf<FinanceTransaction>()
    var accountsList = mutableListOf<Account>()
    var debtsList = mutableListOf<Debt>()
    var budgetsList = listOf<BudgetProgress>()
    var recurringList = listOf<RecurringTransaction>()
    var bills = listOf<Bill>()
    var goals = listOf<SavingsGoal>()
    var gifts = 0
    var mission: WelcomeMissionStatus? = null
    var claim = WelcomeMissionClaimResult(ok = true, kind = "cashback", cashbackCents = 200)
    var income: IncomeStatus? = null
    var categories = listOf<UserCategory>()
    var aiConsent = true
    var parsed: ParsedVoiceTransaction? = null
    var answer = AskFinancesResponse(answer = "Gastaste $45 en súper este mes.")
    var advice: PaymentAdviceResponse? = null
    var nets = listOf<BigDecimal>()
    var withinBudgets: Boolean? = null
    val added = mutableListOf<NewTransaction>()
    val contributions = mutableListOf<Pair<SavingsGoal, BigDecimal>>()
    val deleted = mutableListOf<FinanceTransaction>()
    var parseCalls = 0
    var askCalls = 0

    override suspend fun fetchDay(userId: String, day: Instant) = this.day.toList()
    override suspend fun fetchSince(userId: String, since: Instant, limit: Long) = recent.toList()
    override suspend fun fetchRecent(userId: String, limit: Long) = recent.take(limit.toInt())
    override suspend fun search(userId: String, query: String) = (day + recent).filter { it.description?.contains(query, true) == true }
    override suspend fun pastDailyNets(userId: String, days: Int) = nets
    override suspend fun addTransaction(new: NewTransaction): FinanceTransaction {
        added += new
        return FinanceTransaction("new-${added.size}", new.userId, new.accountId, new.amount, new.movementType, new.category, new.description, new.tags, occurredAt = new.occurredAt, createdAt = new.occurredAt)
    }
    override suspend fun updateTransaction(transaction: FinanceTransaction, magnitude: BigDecimal, type: MovementType, category: String?, description: String?) =
        transaction.copy(amount = type.signedAmount(magnitude), movementType = type, category = category, description = description)
    override suspend fun deleteTransaction(transaction: FinanceTransaction) { deleted += transaction }
    override suspend fun transactionsByAccount(accountId: String, limit: Long) = (day + recent).filter { it.accountId == accountId }
    override suspend fun countByAccount(accountId: String) = transactionsByAccount(accountId, 50).size.toLong()
    override suspend fun accounts(userId: String) = accountsList.toList()
    override suspend fun addAccount(new: NewAccount) = account("acc-${accountsList.size + 1}", new.name, new.type, new.balance.toPlainString()).also { accountsList += it }
    override suspend fun updateAccountType(accountId: String, type: AccountType) {}
    override suspend fun renameAccount(accountId: String, name: String) {}
    override suspend fun deleteAccount(accountId: String, moveTo: String?) {}
    override suspend fun setPrimaryAccount(accountId: String?) {}
    override suspend fun mostUsedAccountId(userId: String, accounts: List<Account>) = accounts.firstOrNull()?.id
    override suspend fun transfer(amount: BigDecimal, source: Account, destination: Account, userId: String) {}
    override suspend fun setAvailableOn(date: LocalDate?, accountId: String) {}
    override suspend fun saveBalance(entered: BigDecimal, account: Account) {}
    override suspend fun debts(userId: String) = debtsList.toList()
    override suspend fun addDebt(new: NewDebt) {}
    override suspend fun payDebt(debtId: String, amount: BigDecimal, accountId: String, creditor: String, userId: String) {}
    override suspend fun budgets(userId: String) = budgetsList
    override suspend fun lastMonthWithinAllBudgets(budgets: List<BudgetProgress>, userId: String) = withinBudgets
    override suspend fun recurring(userId: String) = recurringList
    override suspend fun logRecurringPayment(item: RecurringTransaction, userId: String, amount: BigDecimal?) {}
    override suspend fun saveRecurringSuggestion(name: String, amount: BigDecimal, dayOfMonth: Int, accountId: String, category: String?, userId: String, logPayment: Boolean) {}
    override suspend fun pendingBills(userId: String) = bills
    override suspend fun savingsGoals(userId: String) = goals
    override suspend fun contribute(goal: SavingsGoal, amount: BigDecimal, userId: String) { contributions += goal to amount }
    override suspend fun activeGiftsCount(userId: String) = gifts
    override suspend fun welcomeMission() = mission
    override suspend fun claimWelcomeMission() = claim
    override suspend fun incomeStatus() = income
    override suspend fun pointsByTransaction(userId: String, day: Instant) = emptyMap<String, Int>()
    override suspend fun healthBits(userId: String): ProfileHealthBits? = null
    override suspend fun hasDgiConsent(userId: String) = true
    override suspend fun userCategories() = categories
    override suspend fun hasAIConsent(userId: String) = aiConsent
    override suspend fun parseVoice(transcript: String): ParsedVoiceTransaction { parseCalls++; return parsed ?: error("sin IA") }
    override suspend fun askByVoice(question: String): AskFinancesResponse { askCalls++; return answer }
    override suspend fun paymentAdvice(userId: String, incomeAmount: BigDecimal) = advice
}
