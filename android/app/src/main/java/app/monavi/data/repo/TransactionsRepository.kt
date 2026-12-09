package app.monavi.data.repo

import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.isoSeconds
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

/**
 * Core/Supabase/TransactionsRepository.swift: logica de movimientos
 * compartida entre el "cuaderno del dia" y la pantalla de cuentas, para
 * que ambos caminos escriban exactamente igual.
 *
 * Efectos de iOS que NO estan aqui (los hace quien llama): recordatorio
 * diario (`NotificationManager.scheduleDailyLogReminders`), «Págate primero»
 * y «Redondeo» (`SavingsAutomation.didAdd`) y cancelar el recordatorio de
 * escanear factura al borrar.
 */
object TransactionsRepository {
    private const val TABLE = "transactions"

    /**
     * Se llama con cada movimiento nuevo, después de guardarlo y de mover el saldo. En iOS
     * `add` llama a `SavingsAutomation.shared.didAdd` («Págate primero» y «Redondeo»); aquí
     * la app lo conecta en `MonAviApp` (la capa de datos no conoce las pantallas).
     */
    @Volatile var onAdded: ((FinanceTransaction) -> Unit)? = null

    /**
     * Se llama después de borrar de verdad un movimiento. En iOS `delete` cancela el aviso
     * «Escanea la factura de este pago»; aquí lo conecta `ReminderSystem` (system/reminders).
     */
    @Volatile var onDeleted: ((FinanceTransaction) -> Unit)? = null

    suspend fun fetchToday(userId: String): List<FinanceTransaction> = fetchDay(userId, Instant.now())

    /**
     * Movimientos de ese dia: los que ocurrieron ese dia y tambien los que
     * se registraron ese dia con otra fecha (ej. una factura de ayer
     * escaneada hoy). Lo mas nuevo primero.
     */
    suspend fun fetchDay(userId: String, date: Instant, zone: ZoneId = ZoneId.systemDefault()): List<FinanceTransaction> {
        val (start, end) = localDayBounds(date, zone)
        val from = isoSeconds(start)
        val to = isoSeconds(end)
        return db.from(TABLE).select {
            filter {
                eq("user_id", userId)
                or {
                    and {
                        gte("occurred_at", from)
                        lt("occurred_at", to)
                    }
                    and {
                        gte("created_at", from)
                        lt("created_at", to)
                    }
                }
            }
            order("created_at", Order.DESCENDING)
        }.decodeList()
    }

    /** Todos los movimientos del usuario, sin limite — para exportar a CSV. */
    suspend fun fetchAll(userId: String): List<FinanceTransaction> =
        db.from(TABLE).select {
            filter { eq("user_id", userId) }
            order("occurred_at", Order.DESCENDING)
        }.decodeList()

    /** Movimientos desde una fecha (gastos que se repiten), con tope de filas. */
    suspend fun fetchSince(userId: String, date: Instant, limit: Long = 1500): List<FinanceTransaction> =
        db.from(TABLE).select {
            filter {
                eq("user_id", userId)
                gte("occurred_at", isoSeconds(date))
            }
            order("occurred_at", Order.DESCENDING)
            limit(limit)
        }.decodeList()

    /** Un movimiento por su id (null si ya no existe). */
    suspend fun fetch(id: String): FinanceTransaction? =
        db.from(TABLE).select {
            filter { eq("id", id) }
            limit(1)
        }.decodeList<FinanceTransaction>().firstOrNull()

    suspend fun fetchRecent(userId: String, limit: Long = 20): List<FinanceTransaction> =
        db.from(TABLE).select {
            filter { eq("user_id", userId) }
            order("occurred_at", Order.DESCENDING)
            limit(limit)
        }.decodeList()

    /** Busca por descripcion, o por etiqueta si el texto empieza con "#". */
    suspend fun search(userId: String, query: String): List<FinanceTransaction> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("#")) {
            val tag = trimmed.drop(1)
            if (tag.isEmpty()) return emptyList()
            return db.from(TABLE).select {
                filter {
                    eq("user_id", userId)
                    contains("tags", listOf(tag))
                }
                order("occurred_at", Order.DESCENDING)
            }.decodeList()
        }
        return db.from(TABLE).select {
            filter {
                eq("user_id", userId)
                ilike("description", "%$trimmed%")
            }
            order("occurred_at", Order.DESCENDING)
        }.decodeList()
    }

    /** Neto (entradas - salidas) de cada uno de los `days` dias anteriores a hoy (sin orden). */
    suspend fun fetchPastDailyNets(
        userId: String,
        days: Int,
        before: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<BigDecimal> {
        val today = before.atZone(zone).toLocalDate().atStartOfDay(zone)
        val start = today.minusDays(days.toLong())
        val rows = db.from(TABLE).select {
            filter {
                eq("user_id", userId)
                gte("occurred_at", filterDate(start.toInstant()))
                lt("occurred_at", filterDate(today.toInstant()))
            }
        }.decodeList<FinanceTransaction>()
        return rows.groupBy { it.occurredAt.atZone(zone).toLocalDate() }
            .values.map { dayRows -> dayRows.fold(BigDecimal.ZERO) { acc, t -> acc + t.amount } }
    }

    /** AccountTransferView: historial de una cuenta (lo mas reciente primero). */
    suspend fun fetchByAccount(accountId: String, limit: Long = 50): List<FinanceTransaction> =
        db.from(TABLE).select {
            filter { eq("account_id", accountId) }
            order("occurred_at", Order.DESCENDING)
            limit(limit)
        }.decodeList()

    /** AccountTransferView: cuantos movimientos tiene una cuenta (antes de borrarla). */
    suspend fun countByAccount(accountId: String): Long =
        db.from(TABLE).select(Columns.list("id")) {
            head = true
            count(Count.EXACT)
            filter { eq("account_id", accountId) }
        }.countOrNull() ?: 0

    @Serializable
    private data class AccountIdRow(@kotlinx.serialization.SerialName("account_id") val accountId: String)

    /**
     * DayJournalViewModel: `account_id` de los movimientos de los ultimos
     * 30 dias (para sugerir la cuenta mas usada). Si falla, lista vacia.
     */
    suspend fun recentAccountIds(userId: String, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): List<String> {
        val since = now.atZone(zone).minusDays(30).toInstant()
        return runCatching {
            db.from(TABLE).select(Columns.list("account_id")) {
                filter {
                    eq("user_id", userId)
                    gte("occurred_at", isoSeconds(since))
                }
                limit(1000)
            }.decodeList<AccountIdRow>().map { it.accountId }
        }.getOrDefault(emptyList())
    }

    suspend fun add(new: NewTransaction): FinanceTransaction {
        val created = db.from(TABLE).insert(new) {
            select()
            single()
        }.decodeAs<FinanceTransaction>()
        applyToAccountBalance(new.accountId, new.amount)
        onAdded?.invoke(created)
        return created
    }

    /**
     * Editar un movimiento: la cuenta queda fija; el saldo se corrige con
     * la diferencia (se resta el monto viejo y se suma el nuevo).
     */
    suspend fun update(
        transaction: FinanceTransaction,
        magnitude: BigDecimal,
        movementType: MovementType,
        category: String?,
        description: String?,
    ): FinanceTransaction {
        val newSignedAmount = movementType.signedAmount(magnitude)
        val delta = newSignedAmount - transaction.amount
        val updated = db.from(TABLE).update(buildJsonObject {
            putMoney("amount", newSignedAmount)
            put("movement_type", movementType.raw)
            // Encodable sintetizado de iOS: los opcionales en nil no viajan.
            if (category != null) put("category", category)
            if (description != null) put("description", description)
        }) {
            filter { eq("id", transaction.id) }
            select()
            single()
        }.decodeAs<FinanceTransaction>()
        if (delta.signum() != 0) applyToAccountBalance(transaction.accountId, delta)
        return updated
    }

    @Serializable
    private data class DeletedRow(val id: String)

    /** Solo devuelve el monto al saldo si de verdad se borro (si la base lo bloquea, no se toca nada). */
    suspend fun delete(transaction: FinanceTransaction) {
        val deleted = db.from(TABLE).delete {
            filter { eq("id", transaction.id) }
            select(Columns.list("id"))
        }.decodeList<DeletedRow>()
        if (deleted.isEmpty()) return
        onDeleted?.invoke(transaction)
        applyToAccountBalance(transaction.accountId, transaction.amount.negate())
    }

    private suspend fun applyToAccountBalance(accountId: String, delta: BigDecimal) {
        db.postgrest.rpc("increment_account_balance", buildJsonObject {
            put("p_account_id", accountId)
            putMoney("p_delta", delta)
        })
    }
}
