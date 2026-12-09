package app.monavi.features.levels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import app.monavi.core.L
import app.monavi.core.levels.HabitEngine
import app.monavi.data.model.Budget
import app.monavi.data.model.DgiReceiptStatus
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.SavingsContribution
import app.monavi.data.model.SavingsGoal
import app.monavi.data.repo.BudgetsRepository
import app.monavi.data.repo.CardPointsRepository
import app.monavi.data.repo.DgiReceiptsRepository
import app.monavi.data.repo.SavingsRepository
import app.monavi.data.repo.TransactionsRepository
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Port de MonAvi/Features/Levels/LevelsViewModel.swift.

interface LevelsBackend {
    suspend fun fetchTransactions(userId: String): List<FinanceTransaction>
    suspend fun fetchBudgets(userId: String): List<Budget>
    suspend fun fetchGoals(userId: String): List<SavingsGoal>
    suspend fun fetchContributions(userId: String): List<SavingsContribution>
    /** Fechas de las facturas verificadas (si falla, vacío). */
    suspend fun verifiedReceiptDates(userId: String): List<Instant>
    /** `habit_points_earned` del servidor; null si no se pudo leer. */
    suspend fun serverTotalXP(userId: String): Int?
    suspend fun habitPointsThisMonth(userId: String): Int
}

object SupabaseLevelsBackend : LevelsBackend {
    override suspend fun fetchTransactions(userId: String) = TransactionsRepository.fetchAll(userId)
    override suspend fun fetchBudgets(userId: String) = BudgetsRepository.fetchAll(userId)
    override suspend fun fetchGoals(userId: String) = SavingsRepository.fetchGoalsUnordered(userId)
    override suspend fun fetchContributions(userId: String) = SavingsRepository.fetchContributions(userId)
    override suspend fun verifiedReceiptDates(userId: String): List<Instant> =
        runCatching { DgiReceiptsRepository.fetchAll(userId) }.getOrDefault(emptyList())
            .filter { it.status == DgiReceiptStatus.CONFIRMADA }
            .map { it.dgiCheckedAt ?: it.scannedAt }
    override suspend fun serverTotalXP(userId: String): Int? =
        runCatching { CardPointsRepository.fetchBalanceOrThrow(userId).habitPointsEarned }.getOrNull()
    override suspend fun habitPointsThisMonth(userId: String) = CardPointsRepository.habitPointsThisMonth(userId)
}

class LevelsViewModel(
    private val backend: LevelsBackend = SupabaseLevelsBackend,
    private val engine: () -> HabitEngine = { HabitEngine() },
) : ViewModel() {
    var progress by mutableStateOf<HabitEngine.Progress?>(null)
        private set
    var goalsById by mutableStateOf<Map<String, SavingsGoal>>(emptyMap())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    suspend fun refresh(userId: String) {
        isLoading = true
        try {
            val transactions = backend.fetchTransactions(userId)
            val budgets = backend.fetchBudgets(userId)
            val goals = backend.fetchGoals(userId)
            val contributions = backend.fetchContributions(userId)
            // Las facturas ya no dan puntos (dan cashback); solo cuentan para sus insignias.
            val verified = backend.verifiedReceiptDates(userId)
            val local = engine().progress(HabitEngine.Input(transactions, budgets, goals, contributions, verified))
            // El nivel sale de los puntos que calculó el servidor; si no se pudo leer, el local.
            val total = backend.serverTotalXP(userId)
            progress = if (total != null) local.withServerTotals(total, backend.habitPointsThisMonth(userId)) else local
            goalsById = goals.associateBy { it.id }
        } catch (e: Exception) {
            errorMessage = L("No se pudo cargar tu nivel. Intenta de nuevo más tarde.")
        } finally {
            isLoading = false
        }
    }
}

private val MaturesFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es-US"))

/** "Madura el 9 dic" (`.dateTime.day().month(.abbreviated)` con `.monavi`). */
internal fun maturesText(date: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    L("Madura el %@", MaturesFormatter.format(date.atZone(zone)).replace(".", ""))

