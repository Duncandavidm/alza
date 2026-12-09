package app.monavi.data.repo

import app.monavi.data.model.MovementType
import app.monavi.data.model.NewRecurringTransaction
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.model.isoSeconds
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.time.Instant

/**
 * Features/Recurring/RecurringTransactionsViewModel.swift,
 * RecurringSuggestionsModel.swift (+ ReminderScheduler, FinancialHealthView,
 * BudgetPlanContext). Los avisos (`scheduleRecurringReminders`) quedan para
 * quien llama.
 */
object RecurringRepository {
    private const val TABLE = "recurring_transactions"

    suspend fun fetchAll(userId: String): List<RecurringTransaction> =
        db.from(TABLE).select {
            filter { eq("user_id", userId) }
            order("day_of_month", Order.ASCENDING)
        }.decodeList()

    /** ReminderScheduler / FinancialHealthView / BudgetPlanContext: sin orden. */
    suspend fun fetchAllUnordered(userId: String): List<RecurringTransaction> =
        db.from(TABLE).select { filter { eq("user_id", userId) } }.decodeList()

    suspend fun add(new: NewRecurringTransaction): RecurringTransaction =
        db.from(TABLE).insert(new) {
            select()
            single()
        }.decodeAs()

    suspend fun delete(itemId: String) {
        db.from(TABLE).delete { filter { eq("id", itemId) } }
    }

    /**
     * "Confirmar" un pago fijo: anota el movimiento (con el monto pagado si
     * vino y es > 0) y marca `last_logged_on`. Devuelve la fecha con que quedo.
     */
    suspend fun logPayment(item: RecurringTransaction, userId: String, amount: BigDecimal? = null): Instant {
        val paid = amount?.takeIf { it.signum() > 0 } ?: item.amount
        TransactionsRepository.add(
            NewTransaction(
                userId = userId,
                accountId = item.accountId,
                amount = item.movementType.signedAmount(paid),
                movementType = item.movementType,
                category = item.category,
                description = item.name,
                occurredAt = Instant.now(),
            )
        )
        val today = Instant.now()
        markLogged(item.id, today)
        return today
    }

    /** `last_logged_on` = `ISO8601DateFormatter().string(from:)` (la columna es `date`). */
    suspend fun markLogged(itemId: String, at: Instant = Instant.now()) {
        db.from(TABLE).update(buildJsonObject { put("last_logged_on", isoSeconds(at)) }) {
            filter { eq("id", itemId) }
        }
    }

    /** Una recurrente por id (accion de la notificacion). */
    suspend fun fetchItem(id: String): RecurringTransaction =
        db.from(TABLE).select {
            filter { eq("id", id) }
            single()
        }.decodeAs()

    /** RecurringSuggestions.save: crea un gasto fijo sugerido y, si se pide, anota el pago. */
    suspend fun saveSuggestion(
        name: String,
        amount: BigDecimal,
        dayOfMonth: Int,
        accountId: String,
        category: String?,
        userId: String,
        logPayment: Boolean,
    ) {
        val created = add(
            NewRecurringTransaction(
                userId = userId,
                accountId = accountId,
                name = name,
                amount = amount,
                movementType = MovementType.GASTO,
                category = category,
                dayOfMonth = dayOfMonth.coerceIn(1, 31),
            )
        )
        if (logPayment) logPayment(created, userId, amount)
    }
}
