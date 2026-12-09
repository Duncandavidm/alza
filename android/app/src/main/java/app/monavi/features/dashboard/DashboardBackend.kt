package app.monavi.features.dashboard

import app.monavi.data.model.PaymentAdviceResponse
import app.monavi.data.model.DebtPayoffStrategy
import app.monavi.core.MonAviStores
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.AskFinancesResponse
import app.monavi.data.model.Bill
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.Debt
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.IncomeStatus
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewAccount
import app.monavi.data.model.NewDebt
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.ParsedVoiceTransaction
import app.monavi.data.model.ProfileHealthBits
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.model.SavingsGoal
import app.monavi.data.model.UserCategory
import app.monavi.data.model.WelcomeMissionClaimResult
import app.monavi.data.model.WelcomeMissionStatus
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.BillsRepository
import app.monavi.data.repo.BudgetsRepository
import app.monavi.data.repo.CardPointsRepository
import app.monavi.data.repo.DebtsRepository
import app.monavi.data.repo.IncomeVerificationRepository
import app.monavi.data.repo.InsightsRepository
import app.monavi.data.repo.PaymentAdviceRepository
import app.monavi.features.insights.AIConsentCenter
import app.monavi.data.repo.ProfileRepository
import app.monavi.data.repo.RecurringRepository
import app.monavi.data.repo.RewardsRepository
import app.monavi.data.repo.SavingsRepository
import app.monavi.data.repo.TransactionsRepository
import app.monavi.data.repo.UserCategoriesRepository
import app.monavi.data.repo.UtilityFunctionsRepository
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * Todo lo que Hoy (y las hojas que abre) necesita de los repositorios. La pantalla nunca
 * habla con Supabase directo; las pruebas reemplazan esto por un falso en memoria.
 */
interface DashboardBackend {
    suspend fun fetchDay(userId: String, day: Instant): List<FinanceTransaction>
    suspend fun fetchSince(userId: String, since: Instant, limit: Long = 1500): List<FinanceTransaction>
    suspend fun fetchRecent(userId: String, limit: Long = 20): List<FinanceTransaction>
    suspend fun search(userId: String, query: String): List<FinanceTransaction>
    suspend fun pastDailyNets(userId: String, days: Int): List<BigDecimal>
    suspend fun addTransaction(new: NewTransaction): FinanceTransaction
    suspend fun updateTransaction(transaction: FinanceTransaction, magnitude: BigDecimal, type: MovementType, category: String?, description: String?): FinanceTransaction
    suspend fun deleteTransaction(transaction: FinanceTransaction)
    suspend fun transactionsByAccount(accountId: String, limit: Long = 50): List<FinanceTransaction>
    suspend fun countByAccount(accountId: String): Long

    suspend fun accounts(userId: String): List<Account>
    suspend fun addAccount(new: NewAccount): Account
    suspend fun updateAccountType(accountId: String, type: AccountType)
    suspend fun renameAccount(accountId: String, name: String)
    suspend fun deleteAccount(accountId: String, moveTo: String?)
    suspend fun setPrimaryAccount(accountId: String?)
    suspend fun mostUsedAccountId(userId: String, accounts: List<Account>): String?
    suspend fun transfer(amount: BigDecimal, source: Account, destination: Account, userId: String)
    suspend fun setAvailableOn(date: LocalDate?, accountId: String)
    suspend fun saveBalance(entered: BigDecimal, account: Account)

    suspend fun debts(userId: String): List<Debt>
    suspend fun addDebt(new: NewDebt)
    suspend fun payDebt(debtId: String, amount: BigDecimal, accountId: String, creditor: String, userId: String)

    suspend fun budgets(userId: String): List<BudgetProgress>
    suspend fun lastMonthWithinAllBudgets(budgets: List<BudgetProgress>, userId: String): Boolean?
    suspend fun recurring(userId: String): List<RecurringTransaction>
    suspend fun logRecurringPayment(item: RecurringTransaction, userId: String, amount: BigDecimal?)
    suspend fun saveRecurringSuggestion(name: String, amount: BigDecimal, dayOfMonth: Int, accountId: String, category: String?, userId: String, logPayment: Boolean)
    suspend fun pendingBills(userId: String): List<Bill>
    suspend fun savingsGoals(userId: String): List<SavingsGoal>
    suspend fun contribute(goal: SavingsGoal, amount: BigDecimal, userId: String)
    suspend fun activeGiftsCount(userId: String): Int
    suspend fun welcomeMission(): WelcomeMissionStatus?
    suspend fun claimWelcomeMission(): WelcomeMissionClaimResult
    suspend fun incomeStatus(): IncomeStatus?
    suspend fun pointsByTransaction(userId: String, day: Instant): Map<String, Int>
    suspend fun healthBits(userId: String): ProfileHealthBits?
    suspend fun hasDgiConsent(userId: String): Boolean
    suspend fun userCategories(): List<UserCategory>

    /**
     * Permiso de IA para la voz (iOS: `AIConsentCenter.shared.requestIfNeeded()`): true si ya lo dio;
     * si no, lo pide con la hoja de `AIConsentHost` (montado en MainScreen) y espera la respuesta.
     */
    suspend fun hasAIConsent(userId: String): Boolean
    suspend fun parseVoice(transcript: String): ParsedVoiceTransaction
    suspend fun askByVoice(question: String): AskFinancesResponse

    /** «¿Qué pagar primero?» después de anotar un ingreso (PaymentAdviceService.fetch). */
    suspend fun paymentAdvice(userId: String, incomeAmount: BigDecimal): PaymentAdviceResponse? = null
}

/** Implementación real: solo delega en los repositorios de `data/repo`. */
object RepositoryDashboardBackend : DashboardBackend {
    override suspend fun fetchDay(userId: String, day: Instant) = TransactionsRepository.fetchDay(userId, day)
    override suspend fun fetchSince(userId: String, since: Instant, limit: Long) = TransactionsRepository.fetchSince(userId, since, limit)
    override suspend fun fetchRecent(userId: String, limit: Long) = TransactionsRepository.fetchRecent(userId, limit)
    override suspend fun search(userId: String, query: String) = TransactionsRepository.search(userId, query)
    override suspend fun pastDailyNets(userId: String, days: Int) = TransactionsRepository.fetchPastDailyNets(userId, days)
    override suspend fun addTransaction(new: NewTransaction) = TransactionsRepository.add(new)
    override suspend fun updateTransaction(transaction: FinanceTransaction, magnitude: BigDecimal, type: MovementType, category: String?, description: String?) =
        TransactionsRepository.update(transaction, magnitude, type, category, description)
    override suspend fun deleteTransaction(transaction: FinanceTransaction) = TransactionsRepository.delete(transaction)
    override suspend fun transactionsByAccount(accountId: String, limit: Long) = TransactionsRepository.fetchByAccount(accountId, limit)
    override suspend fun countByAccount(accountId: String) = TransactionsRepository.countByAccount(accountId)

    override suspend fun accounts(userId: String) = AccountsRepository.fetchAll(userId)
    override suspend fun addAccount(new: NewAccount) = AccountsRepository.add(new)
    override suspend fun updateAccountType(accountId: String, type: AccountType) = AccountsRepository.updateType(accountId, type)
    override suspend fun renameAccount(accountId: String, name: String) = AccountsRepository.rename(accountId, name)
    override suspend fun deleteAccount(accountId: String, moveTo: String?) = AccountsRepository.delete(accountId, moveTo)
    override suspend fun setPrimaryAccount(accountId: String?) {
        AccountsRepository.setPrimaryAccount(accountId)
        app.monavi.core.PrimaryAccount.cache(accountId)
    }
    override suspend fun mostUsedAccountId(userId: String, accounts: List<Account>) = AccountsRepository.mostUsedAccountId(userId, accounts)
    override suspend fun transfer(amount: BigDecimal, source: Account, destination: Account, userId: String) = AccountsRepository.transfer(amount, source, destination, userId)
    override suspend fun setAvailableOn(date: LocalDate?, accountId: String) = AccountsRepository.setAvailableOn(date, accountId)
    override suspend fun saveBalance(entered: BigDecimal, account: Account) = AccountsRepository.saveBalance(entered, account)

    override suspend fun debts(userId: String) = DebtsRepository.fetchAll(userId)
    override suspend fun addDebt(new: NewDebt) = DebtsRepository.insert(new)
    override suspend fun payDebt(debtId: String, amount: BigDecimal, accountId: String, creditor: String, userId: String) =
        PaymentAdviceRepository.payDebt(debtId, amount, accountId, creditor, userId)

    override suspend fun budgets(userId: String) = BudgetsRepository.fetchProgress(userId)
    override suspend fun lastMonthWithinAllBudgets(budgets: List<BudgetProgress>, userId: String) =
        BudgetsRepository.lastMonthWithinAllBudgets(budgets.map { it.budget }, userId)
    override suspend fun recurring(userId: String) = RecurringRepository.fetchAll(userId)
    override suspend fun logRecurringPayment(item: RecurringTransaction, userId: String, amount: BigDecimal?) {
        RecurringRepository.logPayment(item, userId, amount)
    }
    override suspend fun saveRecurringSuggestion(name: String, amount: BigDecimal, dayOfMonth: Int, accountId: String, category: String?, userId: String, logPayment: Boolean) =
        RecurringRepository.saveSuggestion(name, amount, dayOfMonth, accountId, category, userId, logPayment)
    override suspend fun pendingBills(userId: String) =
        BillsRepository.fetchAll(userId).filter { it.status == app.monavi.data.model.BillStatus.PENDIENTE }.sortedBy { it.dueDateValue }
    override suspend fun savingsGoals(userId: String) = SavingsRepository.fetchGoals(userId)
    override suspend fun contribute(goal: SavingsGoal, amount: BigDecimal, userId: String) {
        SavingsRepository.contribute(goal, amount, userId)
    }
    override suspend fun activeGiftsCount(userId: String) = RewardsRepository.fetchActiveGiftsOrEmpty(userId).size
    override suspend fun welcomeMission() = RewardsRepository.fetchWelcomeMission()
    override suspend fun claimWelcomeMission() = RewardsRepository.claimWelcomeMission()
    override suspend fun incomeStatus(): IncomeStatus? = runCatching { IncomeVerificationRepository.status() }.getOrNull()
    override suspend fun pointsByTransaction(userId: String, day: Instant) = CardPointsRepository.pointsByTransaction(userId, day)
    override suspend fun healthBits(userId: String) = ProfileRepository.fetchHealthBits(userId)
    override suspend fun hasDgiConsent(userId: String) = ProfileRepository.hasDgiScanConsent(userId)
    override suspend fun userCategories() = UserCategoriesRepository.fetchAll()

    override suspend fun hasAIConsent(userId: String) = AIConsentCenter.requestIfNeeded(userId)
    override suspend fun parseVoice(transcript: String) = UtilityFunctionsRepository.parseVoiceTransaction(transcript)
    override suspend fun askByVoice(question: String) = InsightsRepository.askByVoice(question)
    override suspend fun paymentAdvice(userId: String, incomeAmount: BigDecimal): PaymentAdviceResponse {
        val strategy = DebtPayoffStrategy.fromRaw(MonAviStores.standard.getString(DebtPayoffStrategy.STORAGE_KEY)) ?: DebtPayoffStrategy.AVALANCHE
        return PaymentAdviceRepository.fetch(userId, incomeAmount, strategy)
    }
}
