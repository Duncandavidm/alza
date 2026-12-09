package app.monavi.data.repo

import app.monavi.core.i18n.tr
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewSavingsContribution
import app.monavi.data.model.NewSavingsGoal
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.SavingsContribution
import app.monavi.data.model.SavingsGoal
import app.monavi.data.model.TransactionCategory
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.time.Instant

/** Error de `contribute` (SavingsGoalError de iOS). */
class SavingsGoalException(message: String) : Exception(message) {
    companion object {
        fun withdrawalExceedsBalance() =
            SavingsGoalException(tr("No puedes retirar más de lo que tienes ahorrado en esta meta."))
    }
}

/**
 * Features/Savings/SavingsGoalsViewModel.swift (+ Onboarding, Levels,
 * SurplusAdviceService). La celebracion de "¡Meta cumplida!" y el fondo de
 * emergencia quedan para quien llama.
 */
object SavingsRepository {
    private const val GOALS = "savings_goals"
    private const val CONTRIBUTIONS = "savings_contributions"

    /** La meta mas cercana primero. */
    suspend fun fetchGoals(userId: String): List<SavingsGoal> =
        db.from(GOALS).select {
            filter { eq("user_id", userId) }
            order("target_date", Order.ASCENDING)
        }.decodeList()

    /** LevelsViewModel: sin orden. */
    suspend fun fetchGoalsUnordered(userId: String): List<SavingsGoal> =
        db.from(GOALS).select { filter { eq("user_id", userId) } }.decodeList()

    suspend fun add(new: NewSavingsGoal): SavingsGoal =
        db.from(GOALS).insert(new) {
            select()
            single()
        }.decodeAs()

    /** OnboardingViewModel: inserta sin pedir la fila de vuelta. */
    suspend fun insert(new: NewSavingsGoal) {
        db.from(GOALS).insert(new)
    }

    suspend fun delete(goalId: String) {
        db.from(GOALS).delete { filter { eq("id", goalId) } }
    }

    suspend fun update(
        goal: SavingsGoal,
        name: String,
        emoji: String,
        targetAmount: BigDecimal,
        targetDate: String,
        accountId: String?,
    ): SavingsGoal =
        db.from(GOALS).update(buildJsonObject {
            put("name", name)
            put("emoji", emoji)
            putMoney("target_amount", targetAmount)
            put("target_date", targetDate)
            // Encodable sintetizado: nil no viaja (no desvincula la cuenta).
            if (accountId != null) put("account_id", accountId)
        }) {
            filter { eq("id", goal.id) }
            select()
            single()
        }.decodeAs()

    /**
     * Aporte (amount > 0) o retiro (amount < 0): ajusta `current_amount`,
     * deja el movimiento en `savings_contributions` y, si la meta tiene
     * cuenta, anota la transferencia real (sale al aportar, vuelve al retirar).
     * Devuelve la meta actualizada (o la misma si amount es 0).
     */
    suspend fun contribute(goal: SavingsGoal, amount: BigDecimal, userId: String): SavingsGoal {
        if (amount.signum() == 0) return goal
        if (amount.signum() < 0 && amount.negate() > goal.currentAmount) {
            throw SavingsGoalException.withdrawalExceedsBalance()
        }
        val newAmount = goal.currentAmount + amount
        val updated = db.from(GOALS).update(buildJsonObject { putMoney("current_amount", newAmount) }) {
            filter { eq("id", goal.id) }
            select()
            single()
        }.decodeAs<SavingsGoal>()

        db.from(CONTRIBUTIONS).insert(NewSavingsContribution(userId = userId, goalId = goal.id, amount = amount))

        val accountId = goal.accountId
        if (accountId != null) {
            TransactionsRepository.add(
                NewTransaction(
                    userId = userId,
                    accountId = accountId,
                    amount = amount.negate(),
                    movementType = MovementType.TRANSFERENCIA,
                    category = TransactionCategory.SAVINGS.raw,
                    description = if (amount.signum() > 0) tr("Aporte a meta: %@", goal.name) else tr("Retiro de meta: %@", goal.name),
                    occurredAt = Instant.now(),
                )
            )
        }
        return updated
    }

    /** LevelsViewModel: historial de aportes, el mas viejo primero. */
    suspend fun fetchContributions(userId: String): List<SavingsContribution> =
        db.from(CONTRIBUTIONS).select {
            filter { eq("user_id", userId) }
            order("created_at", Order.ASCENDING)
        }.decodeList()
}
