package app.monavi.features.paywall

import java.math.BigDecimal

/** Los dos planes de MonAvi Pro (SubscriptionPlan de iOS). */
enum class SubscriptionPlan(val productId: String) {
    Monthly("app.monavi.sub.pro"),
    Annual("app.monavi.sub.pro.annual"),
}

/** `Product.SubscriptionPeriod`: valor + unidad. */
data class BillingPeriod(val value: Int, val unit: Unit) {
    enum class Unit { Day, Week, Month, Year }
}

/** Lo que el paywall necesita de un producto de la tienda. */
data class BillingProduct(
    val plan: SubscriptionPlan,
    val price: BigDecimal,
    /** ISO 4217 (p. ej. "USD"). */
    val currencyCode: String,
    val period: BillingPeriod,
    /** Prueba gratis de introducción, si el producto trae una. */
    val freeTrial: BillingPeriod?,
)

sealed interface PurchaseOutcome {
    data object Success : PurchaseOutcome
    data object Cancelled : PurchaseOutcome
    data object Pending : PurchaseOutcome
    data object Unverified : PurchaseOutcome
    /** Todavía no hay cobro en Android (ver [StubBillingGateway]). */
    data object NotAvailable : PurchaseOutcome
}

/**
 * La tienda detrás del paywall (StoreKit en iOS, Google Play Billing en
 * Android). El paywall solo habla con esta interfaz; la implementación real
 * con Play Billing se conecta cuando los productos existan en Play Console.
 */
interface BillingGateway {
    suspend fun loadProducts(): List<BillingProduct>

    /** `isEligibleForIntroOffer`: la prueba gratis solo se ofrece una vez. */
    suspend fun isEligibleForFreeTrial(product: BillingProduct): Boolean

    suspend fun purchase(product: BillingProduct, userId: String): PurchaseOutcome

    suspend fun restore(): PurchaseOutcome

    /** "Canjear código" (en iOS, la hoja de códigos de oferta de App Store). */
    suspend fun redeemCode(): PurchaseOutcome
}

/**
 * Sin Google Play Billing todavía: los productos son los mismos de
 * MonAvi.storekit (configuración de StoreKit que usa iOS en desarrollo) para
 * que el paywall se vea igual, y comprar / restaurar / canjear responden
 * "todavía no disponible".
 */
object StubBillingGateway : BillingGateway {
    /** Copiados de MonAvi.storekit: 4.99 USD al mes y 49.99 USD al año, ambos con 1 semana gratis (P1W). */
    val storekitProducts = listOf(
        BillingProduct(
            plan = SubscriptionPlan.Monthly,
            price = BigDecimal("4.99"),
            currencyCode = "USD",
            period = BillingPeriod(1, BillingPeriod.Unit.Month),
            freeTrial = BillingPeriod(1, BillingPeriod.Unit.Week),
        ),
        BillingProduct(
            plan = SubscriptionPlan.Annual,
            price = BigDecimal("49.99"),
            currencyCode = "USD",
            period = BillingPeriod(1, BillingPeriod.Unit.Year),
            freeTrial = BillingPeriod(1, BillingPeriod.Unit.Week),
        ),
    )

    override suspend fun loadProducts(): List<BillingProduct> = storekitProducts
    override suspend fun isEligibleForFreeTrial(product: BillingProduct): Boolean = product.freeTrial != null
    override suspend fun purchase(product: BillingProduct, userId: String) = PurchaseOutcome.NotAvailable
    override suspend fun restore() = PurchaseOutcome.NotAvailable
    override suspend fun redeemCode() = PurchaseOutcome.NotAvailable
}
