package app.monavi.data.repo

import app.monavi.data.model.BenefitsResponse
import app.monavi.data.model.FinancialMonth
import app.monavi.data.model.HabitCouponRule
import app.monavi.data.model.HabitCouponsResponse
import app.monavi.data.model.MerchantCategory
import app.monavi.data.model.MonAviJson
import app.monavi.data.model.RedemptionStatusRow
import app.monavi.data.model.RewardItem
import app.monavi.data.model.RewardRedemption
import app.monavi.data.model.RewardsMath
import app.monavi.data.model.WelcomeMissionClaimResult
import app.monavi.data.model.WelcomeMissionStatus
import app.monavi.data.model.foldDiacritics
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Features/Rewards/RewardsRepository.swift (+ HabitCouponsView y
 * Dashboard/WelcomeMissionCard): premios, descuentos de aliados, canjes,
 * cupones por habitos y la mision de bienvenida.
 */
object RewardsRepository {
    private const val BRANCHES = "merchant_branches(id, name, address, maps_url, sort_order)"
    private const val ITEM_SELECT = "*, partner_merchants(*, $BRANCHES)"
    private const val REDEMPTION_SELECT =
        "*, reward_items(*, partner_merchants(*, $BRANCHES)), partner_merchants(*, $BRANCHES)"

    /** Premios activos y disponibles (con su comercio y sucursales), ya ordenados. */
    suspend fun fetchItems(): List<RewardItem> {
        val items = db.from("reward_items").select(Columns.raw(ITEM_SELECT)) {
            filter { eq("status", "active") }
            order("sort_order", Order.ASCENDING)
        }.decodeList<RewardItem>()
        return RewardsMath.sorted(RewardsMath.available(items))
    }

    /** Canjea un premio (RPC `redeem_reward`); la fila vuelve sola y se le pega producto y comercio. */
    suspend fun redeem(item: RewardItem): RewardRedemption {
        val redemption = decodeOne<RewardRedemption>(
            db.postgrest.rpc("redeem_reward", buildJsonObject { put("p_item_id", item.id) }).data
        )
        return redemption.copy(item = item, merchant = item.merchant)
    }

    /** Categorias de comercios (nombre, emoji, orden). Vacio si falla. */
    suspend fun fetchCategoriesOrEmpty(): List<MerchantCategory> = runCatching {
        db.from("merchant_categories").select(Columns.raw("name, emoji, sort_order")) {
            order("sort_order", Order.ASCENDING)
        }.decodeList<MerchantCategory>()
    }.getOrDefault(emptyList())

    /** Descuentos de aliados (RPC `my_benefits`). */
    suspend fun fetchBenefits(): BenefitsResponse = decodeOne(db.postgrest.rpc("my_benefits").data)

    suspend fun fetchBenefitsOrEmpty(): BenefitsResponse = runCatching { fetchBenefits() }.getOrDefault(BenefitsResponse.EMPTY)

    /** Usa un descuento (RPC `use_benefit`). */
    suspend fun useBenefit(item: RewardItem): RewardRedemption {
        val redemption = decodeOne<RewardRedemption>(
            db.postgrest.rpc("use_benefit", buildJsonObject { put("p_item_id", item.id) }).data
        )
        return redemption.copy(item = item, merchant = item.merchant)
    }

    /** "Mis canjes": historial (lo mas nuevo primero) con los productos que falten rellenados. */
    suspend fun fetchMyRedemptions(userId: String): List<RewardRedemption> {
        val rows = db.from("reward_redemptions").select(Columns.raw(REDEMPTION_SELECT)) {
            filter { eq("user_id", userId) }
            order("created_at", Order.DESCENDING)
        }.decodeList<RewardRedemption>()
        return fillingMissingItems(RewardsMath.historyRows(rows))
    }

    /** Si algun canje no trae su producto (premio ya inactivo), se piden con `my_redemption_items`. */
    private suspend fun fillingMissingItems(rows: List<RewardRedemption>): List<RewardRedemption> {
        if (rows.none { it.item == null }) return rows
        val items = runCatching { db.postgrest.rpc("my_redemption_items").decodeList<RewardItem>() }.getOrNull()
            ?: return rows
        return RewardsMath.fillingMissingItems(rows, items)
    }

    /** Estado actual de un canje (para saber cuando el cajero lo valido). null si falla. */
    suspend fun fetchRedemptionStatus(id: String): RedemptionStatusRow? = runCatching {
        db.from("reward_redemptions").select(Columns.raw("status, delivered_at")) {
            filter { eq("id", id) }
            single()
        }.decodeAs<RedemptionStatusRow>()
    }.getOrNull()

    /** Regalos de MonAvi sin usar (el que vence antes primero). */
    suspend fun fetchActiveGifts(userId: String): List<RewardRedemption> {
        val rows = db.from("reward_redemptions").select(Columns.raw(REDEMPTION_SELECT)) {
            filter {
                eq("user_id", userId)
                eq("source", "regalo")
                eq("status", "emitido")
            }
            order("expires_at", Order.ASCENDING)
        }.decodeList<RewardRedemption>()
        return RewardsMath.activeGifts(fillingMissingItems(rows))
    }

    suspend fun fetchActiveGiftsOrEmpty(userId: String): List<RewardRedemption> =
        runCatching { fetchActiveGifts(userId) }.getOrDefault(emptyList())

    /** true si el canje se rechazo porque falta verificar el correo. */
    fun requiresEmailVerification(error: Throwable): Boolean {
        val message = postgrestMessage(error)
        if (message != null && EmailVerificationRepository.isVerificationRequired(message)) return true
        return EmailVerificationRepository.isVerificationRequired(userMessage(error))
    }

    fun userMessage(error: Throwable): String =
        postgrestMessage(error)?.takeIf { it.isNotEmpty() }
            ?: "No se pudo completar el canje. Revisa tu conexión e inténtalo de nuevo."

    // ---- Features/Rewards/HabitCouponsView.swift

    /** Cupones por buenos habitos (RPC `my_habit_coupons`); tolerante: lo que no se entienda queda vacio. */
    suspend fun fetchHabitCoupons(): HabitCouponsResponse = runCatching {
        val element = MonAviJson.parseToJsonElement(db.postgrest.rpc("my_habit_coupons").data)
        val obj = (element as? JsonObject)
            ?: (element as? kotlinx.serialization.json.JsonArray)?.firstOrNull() as? JsonObject
            ?: return HabitCouponsResponse.EMPTY
        HabitCouponsResponse(
            thisMonth = obj["this_month"]?.let { runCatching { MonAviJson.decodeFromJsonElement<FinancialMonth>(it) }.getOrNull() },
            rules = obj["rules"]?.let { runCatching { MonAviJson.decodeFromJsonElement<List<HabitCouponRule>>(it) }.getOrNull() }
                ?: emptyList(),
        )
    }.getOrDefault(HabitCouponsResponse.EMPTY)

    // ---- Features/Dashboard/WelcomeMissionCard.swift

    /** Estado de la mision de bienvenida; null si falla. */
    suspend fun fetchWelcomeMission(): WelcomeMissionStatus? =
        runCatching { decodeOne<WelcomeMissionStatus>(db.postgrest.rpc("welcome_mission_status").data) }.getOrNull()

    /** El servidor revisa las 3 tareas y entrega el premio una sola vez. */
    suspend fun claimWelcomeMission(): WelcomeMissionClaimResult =
        decodeOne(db.postgrest.rpc("claim_welcome_mission").data)
}

/** Usada por `EmailVerificationRepository.isVerificationRequired` (sin tildes ni mayusculas). */
internal fun containsFolded(text: String, needle: String): Boolean =
    foldDiacritics(text).lowercase().contains(foldDiacritics(needle).lowercase())
