package app.monavi.data.repo

import app.monavi.data.model.Account
import app.monavi.data.model.AccountBalanceAdjustment
import app.monavi.data.model.AccountType
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewAccount
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.SavingsAvailability
import app.monavi.data.model.TransactionCategory
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * Lecturas y escrituras de `accounts`. En iOS estan repartidas en
 * DashboardViewModel, DayJournalViewModel, AccountTransferView,
 * AddAccountView, QuickDebtPaymentView, WalletCardLinksView,
 * FinancialHealthView, BudgetPlanContext, FinancialPlanView, BillsViewModel,
 * Core/AccountTransfers.swift, Core/PrimaryAccount.swift, Core/PaymentAdviceActions.swift
 * y los atajos (MonAviShortcuts, QuickExpenseIntent, WatchBridge, DetectBankMovementIntent).
 */
object AccountsRepository {
    private const val TABLE = "accounts"

    /** Las cuentas del usuario, la mas vieja primero (la forma mas comun en iOS). */
    suspend fun fetchAll(userId: String): List<Account> =
        db.from(TABLE).select {
            filter { eq("user_id", userId) }
            order("created_at", Order.ASCENDING)
        }.decodeList()

    /** FinancialHealthView / BudgetPlanContext / AccountTransferView: sin orden. */
    suspend fun fetchAllUnordered(userId: String): List<Account> =
        db.from(TABLE).select { filter { eq("user_id", userId) } }.decodeList()

    @Serializable
    data class IdRow(val id: String)

    /** FinancialPlanView: solo los ids (para saber si ya tiene cuentas). */
    suspend fun fetchIds(userId: String): List<IdRow> =
        db.from(TABLE).select(Columns.list("id")) { filter { eq("user_id", userId) } }.decodeList()

    @Serializable
    data class IdTypeRow(val id: String, val type: String)

    /** QuickExpenseIntent / WatchBridge: `id, type` para elegir la cuenta por defecto. Si falla, vacio. */
    suspend fun fetchIdTypes(userId: String): List<IdTypeRow> = runCatching {
        db.from(TABLE).select(Columns.raw("id, type")) {
            filter { eq("user_id", userId) }
            order("created_at", Order.ASCENDING)
        }.decodeList<IdTypeRow>()
    }.getOrDefault(emptyList())

    @Serializable
    private data class BalanceRow(val balance: app.monavi.data.model.Money)

    /** BillsViewModel.adviseOnSurplus: saldos de todas las cuentas (null si falla). */
    suspend fun fetchBalances(userId: String): List<BigDecimal>? = runCatching {
        db.from(TABLE).select(Columns.list("balance")) { filter { eq("user_id", userId) } }
            .decodeList<BalanceRow>().map { it.balance }
    }.getOrNull()

    /** PaymentAdviceActions: la cuenta de tarjeta vinculada a una deuda (0079). Si falla, null. */
    suspend fun linkedAccountId(debtId: String): String? = runCatching {
        db.from(TABLE).select(Columns.list("id")) {
            filter { eq("debt_id", debtId) }
            limit(1)
        }.decodeList<IdRow>().firstOrNull()?.id
    }.getOrNull()

    @Serializable
    private data class NameRow(val name: String)

    /** PaymentAdviceActions.accountName. */
    suspend fun accountName(id: String): String =
        db.from(TABLE).select(Columns.list("name")) {
            filter { eq("id", id) }
            single()
        }.decodeAs<NameRow>().name

    /** DashboardViewModel / AddAccountView. */
    suspend fun add(new: NewAccount): Account =
        db.from(TABLE).insert(new) {
            select()
            single()
        }.decodeAs()

    /** AccountTransferView: cambiar el tipo de cuenta. */
    suspend fun updateType(accountId: String, newType: AccountType) {
        db.from(TABLE).update(buildJsonObject { put("type", newType.raw) }) { filter { eq("id", accountId) } }
    }

    /** AccountTransferView: renombrar (el texto ya viene recortado a 80 caracteres por la pantalla). */
    suspend fun rename(accountId: String, trimmed: String) {
        db.from(TABLE).update(buildJsonObject { put("name", trimmed) }) { filter { eq("id", accountId) } }
    }

    /** AccountTransferView: borrar una cuenta, moviendo sus movimientos a otra si se eligio (RPC). */
    suspend fun delete(accountId: String, moveTo: String?) {
        db.postgrest.rpc("delete_finance_account", buildJsonObject {
            put("p_account_id", accountId)
            // Encodable sintetizado: nil no viaja.
            if (moveTo != null) put("p_move_to", moveTo)
        })
    }

    /** Core/PrimaryAccount.swift: guarda la cuenta principal en el perfil (0107). null la quita. */
    suspend fun setPrimaryAccount(accountId: String?) {
        db.postgrest.rpc("set_primary_account", buildJsonObject {
            if (accountId != null) put("p_account_id", accountId)
        })
    }

    /**
     * DayJournalViewModel.mostUsedAccountId: la cuenta del dia a dia (no
     * reserva ni pasivo) con mas movimientos en los ultimos 30 dias.
     */
    suspend fun mostUsedAccountId(userId: String, accounts: List<Account>): String? {
        val rows = TransactionsRepository.recentAccountIds(userId)
        val everyday = accounts.filter { !it.type.isReserve && !it.type.isLiability }.map { it.id }.toSet()
        return rows.filter { it in everyday }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    }

    // ---- Core/AccountTransfers.swift

    /**
     * Mueve dinero entre dos cuentas: dos movimientos `transferencia` (sale
     * de una, entra a la otra). Si la de origen ya paso su fecha de
     * bloqueo, se le quita, y se borra el aviso de esa fecha.
     */
    suspend fun transfer(amount: BigDecimal, source: Account, destination: Account, userId: String) {
        val value = amount.abs()
        if (value.signum() <= 0 || source.id == destination.id) return
        TransactionsRepository.add(
            NewTransaction(
                userId = userId,
                accountId = source.id,
                amount = value.negate(),
                movementType = MovementType.TRANSFERENCIA,
                category = TransactionCategory.TRANSFERS.raw,
                description = "Transferencia a ${destination.name}",
                occurredAt = Instant.now(),
            )
        )
        TransactionsRepository.add(
            NewTransaction(
                userId = userId,
                accountId = destination.id,
                amount = value,
                movementType = MovementType.TRANSFERENCIA,
                category = TransactionCategory.TRANSFERS.raw,
                description = "Transferencia desde ${source.name}",
                occurredAt = Instant.now(),
            )
        )
        if (source.availableOn != null && !SavingsAvailability.isLocked(source)) {
            runCatching { setAvailableOn(null, source.id) }
        }
        // NotificationManager.removeSavingsAvailability de iOS: ya movió el dinero.
        app.monavi.system.reminders.Reminders.removeSavingsAvailability(source.id)
    }

    /** Fecha de bloqueo del dinero ("yyyy-MM-dd"); null explicito para quitarla. */
    suspend fun setAvailableOn(date: LocalDate?, accountId: String) {
        db.from(TABLE).update(buildJsonObject {
            if (date == null) put("available_on", JsonNull) else put("available_on", SavingsAvailability.string(date))
        }) { filter { eq("id", accountId) } }
    }

    /** AccountBalanceAdjustment.save: corrige el saldo (en tarjeta, lo que se debe va en negativo). */
    suspend fun saveBalance(entered: BigDecimal, account: Account) {
        db.from(TABLE).update(buildJsonObject {
            putMoney("balance", AccountBalanceAdjustment.storedBalance(entered, account.type))
        }) { filter { eq("id", account.id) } }
    }
}
