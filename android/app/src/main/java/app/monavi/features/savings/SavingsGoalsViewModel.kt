package app.monavi.features.savings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import app.monavi.core.KeyValueStore
import app.monavi.core.L
import app.monavi.core.MonAviStores
import app.monavi.core.savings.EmergencyFund
import app.monavi.core.savings.EmergencyFundLadder
import app.monavi.core.savings.SavingsAutomation
import app.monavi.data.model.Account
import app.monavi.data.model.NewSavingsGoal
import app.monavi.data.model.SavingsGoal
import app.monavi.data.model.SavingsGoalDateFormat
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.SavingsRepository
import app.monavi.features.insights.CelebrationCenter
import app.monavi.features.insights.GroupDHooks
import app.monavi.features.insights.localizedDescription
import app.monavi.features.insights.money
import app.monavi.ui.components.CelebrationEvent
import java.math.BigDecimal
import java.time.ZonedDateTime

// Port de MonAvi/Features/Savings/SavingsGoalsViewModel.swift (+ EmergencyFund.didReachTarget).

interface SavingsGoalsBackend {
    suspend fun fetchGoals(userId: String): List<SavingsGoal>
    suspend fun add(new: NewSavingsGoal): SavingsGoal
    suspend fun delete(goalId: String)
    suspend fun update(goal: SavingsGoal, name: String, emoji: String, targetAmount: BigDecimal, targetDate: String, accountId: String?): SavingsGoal
    suspend fun contribute(goal: SavingsGoal, amount: BigDecimal, userId: String): SavingsGoal
    suspend fun fetchAccounts(userId: String): List<Account>
}

object SupabaseSavingsGoalsBackend : SavingsGoalsBackend {
    override suspend fun fetchGoals(userId: String) = SavingsRepository.fetchGoals(userId)
    override suspend fun add(new: NewSavingsGoal) = SavingsRepository.add(new)
    override suspend fun delete(goalId: String) = SavingsRepository.delete(goalId)
    override suspend fun update(goal: SavingsGoal, name: String, emoji: String, targetAmount: BigDecimal, targetDate: String, accountId: String?) =
        SavingsRepository.update(goal, name, emoji, targetAmount, targetDate, accountId)
    override suspend fun contribute(goal: SavingsGoal, amount: BigDecimal, userId: String) = SavingsRepository.contribute(goal, amount, userId)
    override suspend fun fetchAccounts(userId: String) = AccountsRepository.fetchAll(userId)
}

class SavingsGoalsViewModel(
    private val backend: SavingsGoalsBackend = SupabaseSavingsGoalsBackend,
    private val store: KeyValueStore = MonAviStores.standard,
) : ViewModel() {
    var goals by mutableStateOf<List<SavingsGoal>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    /** Las cuentas para vincular una meta (DashboardViewModel en iOS). */
    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set

    suspend fun refresh(userId: String) {
        isLoading = true
        try {
            goals = backend.fetchGoals(userId)
        } catch (e: Exception) {
            errorMessage = L("No se pudieron cargar tus metas de ahorro: %@", e.localizedDescription())
        } finally {
            isLoading = false
        }
    }

    suspend fun refreshAccounts(userId: String) {
        accounts = runCatching { backend.fetchAccounts(userId) }.getOrDefault(accounts)
    }

    suspend fun add(new: NewSavingsGoal): SavingsGoal {
        val created = backend.add(new)
        goals = (goals + created).sortedBy { it.targetDateValue }
        return created
    }

    suspend fun delete(goal: SavingsGoal) {
        backend.delete(goal.id)
        goals = goals.filter { it.id != goal.id }
    }

    /** Edita nombre/emoji/monto objetivo/fecha/cuenta: no toca currentAmount. */
    suspend fun update(goal: SavingsGoal, name: String, emoji: String, targetAmount: BigDecimal, targetDate: String, accountId: String?) {
        replace(backend.update(goal, name, emoji, targetAmount, targetDate, accountId))
    }

    /** Aporte (amount > 0) o retiro (amount < 0). Lanza el error para que la hoja lo muestre. */
    suspend fun contribute(goal: SavingsGoal, amount: BigDecimal, userId: String) {
        if (amount.signum() == 0) return
        val updated = backend.contribute(goal, amount, userId)
        replace(updated)

        // Llegó a la meta con este aporte: fiesta. En el fondo de emergencia se celebra el
        // escalón y sube al siguiente (1.1.5).
        if (amount.signum() > 0 && goal.targetAmount.signum() > 0 && goal.currentAmount < goal.targetAmount &&
            updated.currentAmount >= updated.targetAmount
        ) {
            if (!didReachEmergencyTarget(updated, userId)) {
                CelebrationCenter.celebrate(
                    CelebrationEvent(
                        emoji = "🏆",
                        title = L("¡Meta cumplida!"),
                        message = L("Llegaste a tu meta «%@». Tu yo del futuro te lo agradece.", goal.name),
                    )
                )
                GroupDHooks.happyMoment()
            }
        }
    }

    /** `EmergencyFund.didReachTarget` (la parte que toca la vista vive aquí). */
    private suspend fun didReachEmergencyTarget(goal: SavingsGoal, userId: String): Boolean {
        if (!EmergencyFund.isEmergencyGoal(goal, userId, store)) return false
        val steps = EmergencyFund.steps(userId, store)
        val done = EmergencyFundLadder.completedCount(goal.currentAmount, steps)
        val saved = money(goal.currentAmount)
        val next = EmergencyFundLadder.currentStep(goal.currentAmount, steps)
        if (next != null) {
            CelebrationCenter.celebrate(
                CelebrationEvent(
                    emoji = EmergencyFundLadder.EMOJI,
                    title = L("¡Escalón %@ de %@!", "$done", "${steps.size}"),
                    message = L("Ya tienes %@ en tu fondo de emergencia. Siguiente escalón: %@ (%@).", saved, next.title, money(next.amount)),
                )
            )
            if (next.amount > goal.targetAmount) {
                runCatching { raise(goal, next) }
            }
        } else {
            CelebrationCenter.celebrate(
                CelebrationEvent(
                    emoji = "🏆",
                    title = L("¡Fondo de emergencia completo!"),
                    message = L("Tienes %@ guardados para imprevistos. Pase lo que pase, estás cubierto.", saved),
                )
            )
        }
        GroupDHooks.happyMoment()
        return true
    }

    private suspend fun raise(goal: SavingsGoal, step: EmergencyFundLadder.Step) {
        val minimumDate = ZonedDateTime.now().plusMonths(3).toInstant()
        val date = maxOf(goal.targetDateValue, minimumDate)
        update(goal, goal.name, goal.emoji, step.amount, SavingsGoalDateFormat.string(date), goal.accountId)
    }

    private fun replace(goal: SavingsGoal) {
        goals = goals.map { if (it.id == goal.id) goal else it }
    }

    companion object {
        /** `SavingsAutomation.pendingRoundUp(userId:)`. */
        fun pendingRoundUp(userId: String, store: KeyValueStore = MonAviStores.standard): BigDecimal =
            store.getString(SavingsAutomation.pendingKey(userId))?.let { runCatching { BigDecimal(it) }.getOrNull() } ?: BigDecimal.ZERO
    }
}
