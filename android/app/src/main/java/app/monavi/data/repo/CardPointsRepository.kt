package app.monavi.data.repo

import app.monavi.data.model.CardTransactionPoints
import app.monavi.data.model.LinkedCard
import app.monavi.data.model.LinkedCardStatus
import app.monavi.data.model.LinkedCardStatusUpdate
import app.monavi.data.model.NewLinkedCard
import app.monavi.data.model.PartnerMerchant
import app.monavi.data.model.PartnerMerchantOffer
import app.monavi.data.model.PartnerOffer
import app.monavi.data.model.PointsBalance
import app.monavi.data.model.Timestamp
import app.monavi.data.model.isCurrent
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Core/Supabase/CardPointsRepository.swift: tarjetas vinculadas,
 * comercios aliados, saldo de cashback/puntos y puntos por habitos. (Y el
 * nombre de comercio aliado de DetectBankMovementIntent.)
 */
object CardPointsRepository {

    suspend fun fetchLinkedCards(userId: String): List<LinkedCard> =
        db.from("linked_cards").select {
            filter {
                eq("user_id", userId)
                neq("status", LinkedCardStatus.REMOVED.raw)
            }
            order("created_at", Order.ASCENDING)
        }.decodeList()

    suspend fun addLinkedCard(new: NewLinkedCard): LinkedCard =
        db.from("linked_cards").insert(new) {
            select()
            single()
        }.decodeAs()

    suspend fun updateStatus(card: LinkedCard, status: LinkedCardStatus) {
        db.from("linked_cards").update(LinkedCardStatusUpdate(status)) { filter { eq("id", card.id) } }
    }

    /** Comercios aliados activos (por nombre), cada uno con su primera oferta vigente. */
    suspend fun fetchActiveOffers(now: Instant = Instant.now()): List<PartnerOffer> {
        val merchants = db.from("partner_merchants").select {
            filter { eq("status", "active") }
            order("name", Order.ASCENDING)
        }.decodeList<PartnerMerchant>()
        val offers = db.from("partner_merchant_offers").select {
            filter { eq("status", "active") }
        }.decodeList<PartnerMerchantOffer>()
        val byMerchant = offers.groupBy { it.merchantId }
        return merchants.map { merchant ->
            PartnerOffer(merchant = merchant, offer = byMerchant[merchant.id]?.firstOrNull { it.isCurrent(now) })
        }
    }

    @Serializable
    private data class NameRow(val name: String)

    /** DetectBankMovementIntent.partnerName: nombres de comercios aliados activos (vacio si falla). */
    suspend fun fetchActivePartnerNames(): List<String> = runCatching {
        db.from("partner_merchants").select(Columns.list("name")) {
            filter { eq("status", "active") }
        }.decodeList<NameRow>().map { it.name }
    }.getOrDefault(emptyList())

    /** Saldo; si no hay fila o falla, en cero. */
    suspend fun fetchBalance(userId: String): PointsBalance =
        runCatching { fetchBalanceOrThrow(userId) }.getOrNull() ?: PointsBalance.zero(userId)

    /** `*`: trae cashback y puntos por habitos; si alguna columna falta, 0. */
    suspend fun fetchBalanceOrThrow(userId: String): PointsBalance =
        db.from("points_balances").select {
            filter { eq("user_id", userId) }
        }.decodeSingleOrNull<PointsBalance>() ?: PointsBalance.zero(userId)

    /** "+X puntos" por movimiento de un dia (id del movimiento -> puntos). Vacio si falla. */
    suspend fun pointsByTransaction(userId: String, day: Instant, zone: ZoneId = ZoneId.systemDefault()): Map<String, Int> {
        val (start, end) = localDayBounds(day, zone)
        val rows = runCatching {
            db.from("card_transactions").select(Columns.raw("transaction_id, points_awarded")) {
                filter {
                    eq("user_id", userId)
                    gte("occurred_at", filterDate(start))
                    lt("occurred_at", filterDate(end))
                }
            }.decodeList<CardTransactionPoints>()
        }.getOrDefault(emptyList())
        val result = LinkedHashMap<String, Int>()
        for (row in rows) {
            val id = row.transactionId ?: continue
            val points = row.pointsAwarded ?: continue
            result[id] = points
        }
        return result
    }

    @Serializable
    private data class ValueRow(val value: Int)

    /** Tope mensual de puntos por habitos (`points_rules`); 200 si no hay o falla. */
    suspend fun habitMonthlyCap(): Int = runCatching {
        db.from("points_rules").select(Columns.list("value")) {
            filter {
                eq("source", "habito")
                eq("key", "monthly_cap_points")
            }
        }.decodeSingleOrNull<ValueRow>()?.value
    }.getOrNull() ?: 200

    @Serializable
    private data class PointsRow(val points: Int)

    /** Puntos por habitos ganados este mes (mes UTC, como el servidor). 0 si falla. */
    suspend fun habitPointsThisMonth(userId: String, now: Instant = Instant.now()): Int {
        val monthStart = now.atZone(ZoneOffset.UTC).toLocalDate().withDayOfMonth(1).atStartOfDay(ZoneOffset.UTC).toInstant()
        val rows = runCatching {
            db.from("points_ledger").select(Columns.list("points")) {
                filter {
                    eq("user_id", userId)
                    eq("source", "habito")
                    gte("occurred_at", filterDate(monthStart))
                }
            }.decodeList<PointsRow>()
        }.getOrDefault(emptyList())
        return rows.sumOf { it.points }
    }

    @Serializable
    private data class OccurredRow(@SerialName("occurred_at") val occurredAt: Timestamp)

    /** Dias seguidos (UTC) con algun movimiento, contando desde ayer hacia atras (ventana de 60 dias). */
    suspend fun currentStreakDays(userId: String, now: Instant = Instant.now()): Int {
        val windowStart = now.atZone(ZoneOffset.UTC).minusDays(60).toInstant()
        val rows = runCatching {
            db.from("transactions").select(Columns.list("occurred_at")) {
                filter {
                    eq("user_id", userId)
                    gte("occurred_at", filterDate(windowStart))
                }
            }.decodeList<OccurredRow>()
        }.getOrDefault(emptyList())
        val days: Set<LocalDate> = rows.map { it.occurredAt.atZone(ZoneOffset.UTC).toLocalDate() }.toSet()
        var cursor = now.atZone(ZoneOffset.UTC).toLocalDate().minusDays(1)
        var streak = 0
        while (cursor in days) {
            streak += 1
            cursor = cursor.minusDays(1)
        }
        return streak
    }
}
