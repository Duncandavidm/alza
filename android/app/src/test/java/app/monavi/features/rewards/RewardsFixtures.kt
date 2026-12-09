package app.monavi.features.rewards

import app.monavi.data.model.BenefitEntry
import app.monavi.data.model.BenefitPeriod
import app.monavi.data.model.BenefitsResponse
import app.monavi.data.model.MerchantBranch
import app.monavi.data.model.MerchantCategory
import app.monavi.data.model.PartnerMerchant
import app.monavi.data.model.PointsBalance
import app.monavi.data.model.RedemptionStatusRow
import app.monavi.data.model.RewardCurrency
import app.monavi.data.model.RewardItem
import app.monavi.data.model.RewardKind
import app.monavi.data.model.RewardRedemption
import app.monavi.data.model.RewardRedemptionSource
import app.monavi.data.model.RewardRedemptionStatus
import java.time.Duration
import java.time.Instant

/** Catálogo de prueba de "Dónde canjear" / "Descuentos para ti" (pruebas y capturas). */
object RewardsFixtures {
    val NOW: Instant = Instant.parse("2026-12-09T15:00:00Z")

    fun merchant(id: String, name: String, category: String, currency: RewardCurrency = RewardCurrency.CASHBACK, branches: List<MerchantBranch>? = null) =
        PartnerMerchant(
            id = id, name = name, ruc = "155-1-2024", status = "active", category = category,
            address = "Calle 50, Ciudad de Panamá", createdAt = NOW, updatedAt = NOW, rewardCurrency = currency, branches = branches,
        )

    val cafe = merchant(
        "m-cafe", "Café Durán", "Cafés",
        branches = listOf(MerchantBranch("b1", "Costa del Este", "Av. Centenario", "https://maps.example/b1", 1)),
    )
    val super99 = merchant("m-super", "Súper 99", "Supermercados")
    val cine = merchant("m-cine", "Cinépolis", "Entretenimiento", RewardCurrency.PUNTOS)

    fun item(
        id: String,
        merchant: PartnerMerchant,
        name: String,
        cost: Int,
        kind: RewardKind = RewardKind.PRODUCTO,
        free: Boolean = false,
        max: Int? = null,
        used: Int? = null,
        description: String? = null,
    ) = RewardItem(
        id = id, merchantId = merchant.id, name = name, itemDescription = description, pointsCost = cost,
        status = "active", sortOrder = 0, merchant = merchant, rewardType = kind, maxRedemptions = max, usedCount = used,
        freeBenefit = free, perUserLimit = if (free) 1 else null, perUserPeriod = if (free) BenefitPeriod.SEMANA else null,
    )

    val latte = item("i-latte", cafe, "Café latte", 350, description = "Tamaño grande")
    val croissant = item("i-crois", cafe, "Croissant de mantequilla", 1200)
    val canasta = item("i-canasta", super99, "Bono de \$5 en compras", 500, kind = RewardKind.MONTO, max = 50, used = 47)
    val entrada = item("i-cine", cine, "Entrada 2D", 900)

    val items = listOf(latte, croissant, canasta, entrada)

    val benefit20 = item("b-20", cafe, "20% de descuento", 0, kind = RewardKind.PORCENTAJE, free = true, description = "En toda la tienda")
    val benefit10 = item("b-10", super99, "10% en frutas y verduras", 0, kind = RewardKind.PORCENTAJE, free = true)

    fun benefits(unlocked: Boolean = true) = BenefitsResponse(
        unlocked = unlocked,
        benefits = listOf(BenefitEntry(benefit20), BenefitEntry(benefit10, usesInPeriod = 1, availableAgainAt = NOW.plus(Duration.ofDays(3)))),
    )

    val categories = listOf(MerchantCategory("Cafés", "☕", 1), MerchantCategory("Supermercados", "🛒", 2), MerchantCategory("Entretenimiento", "🎬", 3))

    val balance = PointsBalance("u1", confirmedPoints = 840, pendingPoints = 125, habitPoints = 300, habitPointsEarned = 1200)

    fun redemption(
        id: String = "r-1",
        item: RewardItem = latte,
        status: RewardRedemptionStatus = RewardRedemptionStatus.EMITIDO,
        source: RewardRedemptionSource? = null,
        expiresIn: Duration = Duration.ofDays(6),
        gift: String? = null,
        createdAgo: Duration = Duration.ofHours(2),
    ) = RewardRedemption(
        id = id, userId = "u1", rewardItemId = item.id, merchantId = item.merchantId, pointsCost = item.pointsCost,
        code = "AB23CD", status = status, expiresAt = NOW.plus(expiresIn), deliveredAt = if (status == RewardRedemptionStatus.ENTREGADO) NOW else null,
        createdAt = NOW.minus(createdAgo), item = item, merchant = item.merchant, currency = item.merchant?.currency, source = source, giftMessage = gift,
    )
}

/** RewardsBackend en memoria. */
class FakeRewardsBackend(
    var items: List<RewardItem> = RewardsFixtures.items,
    var benefits: BenefitsResponse = RewardsFixtures.benefits(),
    var failItems: Boolean = false,
    var redeemError: Throwable? = null,
    var needsEmail: Boolean = false,
) : RewardsBackend {
    var redeemCalls = 0
    var balanceCalls = 0
    var itemsCalls = 0

    override suspend fun fetchItems(): List<RewardItem> {
        itemsCalls++
        if (failItems) error("sin red")
        return items
    }
    override suspend fun fetchBalance(userId: String): PointsBalance { balanceCalls++; return RewardsFixtures.balance }
    override suspend fun fetchBenefitsOrEmpty() = benefits
    override suspend fun fetchCategoriesOrEmpty() = RewardsFixtures.categories
    override suspend fun redeem(item: RewardItem): RewardRedemption {
        redeemCalls++
        if (needsEmail) { needsEmail = false; throw IllegalStateException("email_not_verified") }
        redeemError?.let { throw it }
        return RewardsFixtures.redemption(item = item)
    }
    override suspend fun useBenefit(item: RewardItem): RewardRedemption {
        if (needsEmail) { needsEmail = false; throw IllegalStateException("email_not_verified") }
        return RewardsFixtures.redemption(id = "r-b", item = item, source = RewardRedemptionSource.BENEFICIO, expiresIn = Duration.ofMinutes(15))
    }
    override suspend fun fetchMyRedemptions(userId: String) = listOf(RewardsFixtures.redemption())
    override suspend fun fetchRedemptionStatus(id: String): RedemptionStatusRow? = null
    override fun requiresEmailVerification(error: Throwable) = error.message == "email_not_verified"
    override fun userMessage(error: Throwable) = "Este premio se agotó."
}
