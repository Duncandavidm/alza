package app.monavi.data.repo

import app.monavi.data.model.Bill
import app.monavi.data.model.BillStatus
import app.monavi.data.model.NewBill
import app.monavi.data.model.NewTransaction
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant

/**
 * Features/Bills/BillsViewModel.swift (+ ReminderScheduler). Los avisos de
 * vencimiento y el consejo de excedente (`SurplusAdviceService`) quedan
 * para quien llama.
 */
object BillsRepository {
    private const val TABLE = "bills"

    /** La que vence primero, arriba. */
    suspend fun fetchAll(userId: String): List<Bill> =
        db.from(TABLE).select {
            filter { eq("user_id", userId) }
            order("due_date", Order.ASCENDING)
        }.decodeList()

    /** ReminderScheduler: sin orden. */
    suspend fun fetchAllUnordered(userId: String): List<Bill> =
        db.from(TABLE).select { filter { eq("user_id", userId) } }.decodeList()

    suspend fun add(new: NewBill): Bill =
        db.from(TABLE).insert(new) {
            select()
            single()
        }.decodeAs()

    suspend fun delete(billId: String) {
        db.from(TABLE).delete { filter { eq("id", billId) } }
    }

    /** Marca la cuenta como pagada Y registra el gasto real, en un solo paso. */
    suspend fun markPaid(bill: Bill, userId: String) {
        TransactionsRepository.add(
            NewTransaction(
                userId = userId,
                accountId = bill.accountId,
                amount = bill.movementType.signedAmount(bill.amount),
                movementType = bill.movementType,
                category = bill.category,
                description = bill.name,
                occurredAt = Instant.now(),
            )
        )
        setPaid(bill.id)
    }

    internal suspend fun setPaid(billId: String) {
        db.from(TABLE).update(buildJsonObject { put("status", BillStatus.PAGADA.raw) }) { filter { eq("id", billId) } }
    }
}
