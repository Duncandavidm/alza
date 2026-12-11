package app.monavi.features.paywall

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import app.monavi.data.repo.invokeFunction
import app.monavi.data.model.MonAviJson
import app.monavi.features.settings.PlayStore
import app.monavi.features.settings.openUrl
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.lang.ref.WeakReference
import java.math.BigDecimal
import kotlin.coroutines.resume

/**
 * Google Play Billing detrás del paywall (el SubscriptionStore de iOS con
 * StoreKit 2).
 *
 * - Productos: las dos suscripciones de Play Console con los mismos IDs que
 *   App Store (`app.monavi.sub.pro` y `app.monavi.sub.pro.annual`). El
 *   precio sale del plan base y la prueba gratis de una oferta cuya primera
 *   fase cuesta 0. Play solo devuelve las ofertas para las que la cuenta de
 *   Google es elegible, así que si la oferta llega, la prueba se ofrece
 *   (igual que `isEligibleForIntroOffer`).
 * - Compra: `obfuscatedAccountId` = id del usuario de MonAvi (el
 *   `appAccountToken` de iOS). Después de comprar, la Edge Function
 *   `verify-google-purchase` consulta a Google, confirma (acknowledge) la
 *   compra y guarda Pro en `subscriptions`. Sin esa respuesta no hay Pro.
 * - Renovaciones, cancelaciones y reembolsos llegan al servidor por las
 *   notificaciones en tiempo real (`google-play-notifications`).
 */
class PlayBillingGateway private constructor(context: Context) : BillingGateway {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val connectMutex = Mutex()
    private var activity: WeakReference<Activity>? = null

    /** ProductDetails de la última carga, por product id. */
    private val details = mutableMapOf<String, ProductDetails>()

    /** La compra en curso espera aquí la respuesta de `onPurchasesUpdated`. */
    private var pendingPurchase: CompletableDeferred<Pair<BillingResult, List<Purchase>?>>? = null

    private val listener = PurchasesUpdatedListener { result, purchases ->
        val waiting = pendingPurchase
        if (waiting != null && !waiting.isCompleted) {
            waiting.complete(result to purchases)
        } else if (result.responseCode == BillingResponseCode.OK) {
            // Compra que termina fuera del flujo del paywall (una pendiente
            // que se aprobó o un código canjeado en Play Store).
            scope.launch {
                purchases.orEmpty()
                    .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                    .forEach { runCatching { verify(it) }.onFailure { e -> Log.w(TAG, "verify", e) } }
            }
        }
    }

    private val client: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(listener)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    override suspend fun loadProducts(): List<BillingProduct> {
        ensureConnected()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                SubscriptionPlan.entries.map {
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(it.productId)
                        .setProductType(ProductType.SUBS)
                        .build()
                },
            )
            .build()
        val list: List<ProductDetails> = suspendCancellableCoroutine<List<ProductDetails>?> { cont ->
            client.queryProductDetailsAsync(params) { result, queryResult ->
                if (result.responseCode == BillingResponseCode.OK) {
                    cont.resume(queryResult.productDetailsList)
                } else {
                    lastError = result
                    cont.resume(null)
                }
            }
        } ?: throw BillingException(lastError)

        details.clear()
        return list.mapNotNull { product ->
            val plan = SubscriptionPlan.entries.firstOrNull { it.productId == product.productId } ?: return@mapNotNull null
            val basePhase = basePlanOffer(product)?.pricingPhases?.pricingPhaseList?.lastOrNull() ?: return@mapNotNull null
            details[product.productId] = product
            BillingProduct(
                plan = plan,
                price = BigDecimal(basePhase.priceAmountMicros).movePointLeft(6),
                currencyCode = basePhase.priceCurrencyCode,
                period = parsePeriod(basePhase.billingPeriod) ?: return@mapNotNull null,
                freeTrial = trialOffer(product)?.let(::trialPeriod),
            )
        }
    }

    override suspend fun isEligibleForFreeTrial(product: BillingProduct): Boolean =
        details[product.plan.productId]?.let(::trialOffer) != null

    override suspend fun purchase(product: BillingProduct, userId: String): PurchaseOutcome {
        ensureConnected()
        val productDetails = details[product.plan.productId] ?: return PurchaseOutcome.Unverified
        val offer = trialOffer(productDetails) ?: basePlanOffer(productDetails) ?: return PurchaseOutcome.Unverified
        val host = activity?.get() ?: throw IllegalStateException("No hay pantalla activa para la compra")

        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(productDetails)
                        .setOfferToken(offer.offerToken)
                        .build(),
                ),
            )
            .setObfuscatedAccountId(userId)
            .build()

        val waiting = CompletableDeferred<Pair<BillingResult, List<Purchase>?>>()
        pendingPurchase = waiting
        try {
            val launch = client.launchBillingFlow(host, params)
            if (launch.responseCode != BillingResponseCode.OK) {
                return outcomeForFailure(launch)
            }
            val (result, purchases) = waiting.await()
            if (result.responseCode != BillingResponseCode.OK) return outcomeForFailure(result)
            val purchase = purchases.orEmpty().firstOrNull { product.plan.productId in it.products }
                ?: return PurchaseOutcome.Unverified
            return when (purchase.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> if (verify(purchase)) PurchaseOutcome.Success else PurchaseOutcome.Unverified
                Purchase.PurchaseState.PENDING -> PurchaseOutcome.Pending
                else -> PurchaseOutcome.Unverified
            }
        } finally {
            pendingPurchase = null
        }
    }

    override suspend fun restore(): PurchaseOutcome {
        ensureConnected()
        val purchases = queryActivePurchases()
        if (purchases.isEmpty()) return PurchaseOutcome.Cancelled
        if (purchases.all { it.purchaseState == Purchase.PurchaseState.PENDING }) return PurchaseOutcome.Pending
        var anyVerified = false
        for (purchase in purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }) {
            if (verify(purchase)) anyVerified = true
        }
        return if (anyVerified) PurchaseOutcome.Success else PurchaseOutcome.Unverified
    }

    /** Play no tiene una hoja de códigos dentro de la app: se abre la página
     * de canje de Play Store; la compra llega luego a [listener]. */
    override suspend fun redeemCode(): PurchaseOutcome {
        appContext.openUrl(PlayStore.REDEEM_URL)
        return PurchaseOutcome.Cancelled
    }

    // -- Internos ------------------------------------------------------------

    private var lastError: BillingResult? = null

    private suspend fun ensureConnected() = connectMutex.withLock {
        if (client.isReady) return@withLock
        val result = suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    if (cont.isActive) cont.resume(billingResult)
                }

                override fun onBillingServiceDisconnected() {
                    // enableAutoServiceReconnection reconecta en la próxima llamada.
                }
            })
        }
        if (result.responseCode != BillingResponseCode.OK) throw BillingException(result)
    }

    private suspend fun queryActivePurchases(): List<Purchase> = suspendCancellableCoroutine { cont ->
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(ProductType.SUBS).build()) { result, list ->
            cont.resume(if (result.responseCode == BillingResponseCode.OK) list else emptyList())
        }
    }

    /** Manda el token al servidor; true si quedó Pro activo. */
    private suspend fun verify(purchase: Purchase): Boolean {
        val productId = purchase.products.firstOrNull() ?: return false
        val response = invokeFunction(
            "verify-google-purchase",
            buildJsonObject {
                put("productId", productId)
                put("purchaseToken", purchase.purchaseToken)
            },
        )
        val status = runCatching {
            MonAviJson.parseToJsonElement(response).jsonObject["status"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        val active = status == "active" || status == "in_grace_period"
        // El servidor ya la confirma con Google; esto es solo un respaldo
        // para que Play no la reembolse a los 3 días si esa llamada falló.
        if (active && !purchase.isAcknowledged) {
            suspendCancellableCoroutine { cont ->
                client.acknowledgePurchase(
                    AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build(),
                ) { cont.resume(Unit) }
            }
        }
        return active
    }

    private suspend fun outcomeForFailure(result: BillingResult): PurchaseOutcome = when (result.responseCode) {
        BillingResponseCode.USER_CANCELED -> PurchaseOutcome.Cancelled
        // Ya la tiene en esta cuenta de Google: se restaura.
        BillingResponseCode.ITEM_ALREADY_OWNED -> restore()
        else -> throw BillingException(result)
    }

    class BillingException(result: BillingResult?) :
        Exception(result?.debugMessage?.takeIf { it.isNotBlank() } ?: "Google Play Billing (${result?.responseCode})")

    companion object {
        private const val TAG = "PlayBilling"

        @Volatile private var instance: PlayBillingGateway? = null

        fun get(context: Context): PlayBillingGateway =
            instance ?: synchronized(this) { instance ?: PlayBillingGateway(context).also { instance = it } }

        /** Oferta del plan base (sin offerId). */
        internal fun basePlanOffer(product: ProductDetails): ProductDetails.SubscriptionOfferDetails? =
            product.subscriptionOfferDetails?.firstOrNull { it.offerId == null }

        /** Oferta de prueba gratis: primera fase con precio 0. */
        internal fun trialOffer(product: ProductDetails): ProductDetails.SubscriptionOfferDetails? =
            product.subscriptionOfferDetails?.firstOrNull { offer ->
                offer.offerId != null && offer.pricingPhases.pricingPhaseList.firstOrNull()?.priceAmountMicros == 0L
            }

        private fun trialPeriod(offer: ProductDetails.SubscriptionOfferDetails): BillingPeriod? {
            val phase = offer.pricingPhases.pricingPhaseList.firstOrNull() ?: return null
            val base = parsePeriod(phase.billingPeriod) ?: return null
            return normalize(BillingPeriod(base.value * phase.billingCycleCount.coerceAtLeast(1), base.unit))
        }

        /** "P1W", "P14D", "P1M", "P1Y" (ISO 8601) → [BillingPeriod]. */
        internal fun parsePeriod(iso: String): BillingPeriod? {
            val match = Regex("^P(\\d+)([DWMY])$").find(iso) ?: return null
            val value = match.groupValues[1].toInt()
            val unit = when (match.groupValues[2]) {
                "D" -> BillingPeriod.Unit.Day
                "W" -> BillingPeriod.Unit.Week
                "M" -> BillingPeriod.Unit.Month
                else -> BillingPeriod.Unit.Year
            }
            return normalize(BillingPeriod(value, unit))
        }

        /** 14 días se muestra como "2 semanas", igual que StoreKit. */
        internal fun normalize(period: BillingPeriod): BillingPeriod =
            if (period.unit == BillingPeriod.Unit.Day && period.value % 7 == 0) {
                BillingPeriod(period.value / 7, BillingPeriod.Unit.Week)
            } else {
                period
            }

        internal fun bindActivity(activity: Activity?) {
            instance?.activity = activity?.let(::WeakReference)
        }
    }
}

/** El paywall con Google Play Billing; además deja a mano la pantalla
 * (Activity) que `launchBillingFlow` necesita. */
@Composable
fun rememberPlayPaywallStore(): PaywallStore {
    val context = LocalContext.current
    val store = remember { PaywallStore(PlayBillingGateway.get(context)) }
    DisposableEffect(context) {
        PlayBillingGateway.bindActivity(context.findActivity())
        onDispose { PlayBillingGateway.bindActivity(null) }
    }
    return store
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
