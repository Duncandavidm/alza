package app.monavi.features.paywall

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.tr
import kotlinx.coroutines.CancellationException
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * SubscriptionStore de iOS (la parte que usa el paywall): carga los dos
 * planes, el seleccionado (anual por defecto), la prueba gratis y los
 * errores de compra, con los mismos textos.
 */
class PaywallStore(private val billing: BillingGateway = StubBillingGateway) {
    private val products = mutableStateMapOf<SubscriptionPlan, BillingProduct>()

    var selectedPlan by mutableStateOf(SubscriptionPlan.Annual)
        private set
    var isLoadingProduct by mutableStateOf(false)
        private set
    var purchaseError by mutableStateOf<String?>(null)
        private set
    var freeTrialDurationText by mutableStateOf<String?>(null)
        private set
    var isPurchasing by mutableStateOf(false)
        private set

    val selectedProduct: BillingProduct? get() = products[selectedPlan]

    fun product(plan: SubscriptionPlan): BillingProduct? = products[plan]

    suspend fun loadProduct() {
        if (isLoadingProduct) return
        purchaseError = null
        isLoadingProduct = true
        try {
            val loaded = billing.loadProducts()
            products.clear()
            for (plan in SubscriptionPlan.entries) {
                loaded.firstOrNull { it.plan == plan }?.let { products[plan] = it }
            }
            if (products.isEmpty()) {
                purchaseError = tr("No se encontraron los productos de suscripcion. Revisa que existan en App Store Connect (o en el archivo .storekit local) con esos Product IDs exactos.")
            } else if (products[selectedPlan] == null) {
                // Si el plan preferido (anual) no cargó, cae al otro que sí.
                selectedPlan = SubscriptionPlan.entries.firstOrNull { products[it] != null } ?: selectedPlan
            }
            refreshFreeTrialEligibility()
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            purchaseError = tr("No se pudo cargar el producto: %@", error.message ?: error::class.simpleName)
        } finally {
            isLoadingProduct = false
        }
    }

    suspend fun selectPlan(plan: SubscriptionPlan) {
        if (products[plan] == null) return
        selectedPlan = plan
        refreshFreeTrialEligibility()
    }

    private suspend fun refreshFreeTrialEligibility() {
        val product = selectedProduct
        val trial = product?.freeTrial
        freeTrialDurationText = if (product != null && trial != null && billing.isEligibleForFreeTrial(product)) {
            formattedPeriod(trial)
        } else {
            null
        }
    }

    suspend fun purchase(userId: String?): Boolean {
        val product = selectedProduct ?: return false
        if (userId == null || isPurchasing) return false
        isPurchasing = true
        purchaseError = null
        try {
            return handle(billing.purchase(product, userId))
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            purchaseError = tr("La compra fallo: %@", error.message ?: error::class.simpleName)
            return false
        } finally {
            isPurchasing = false
        }
    }

    suspend fun restore(): Boolean {
        purchaseError = null
        return try {
            handle(billing.restore())
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            purchaseError = tr("No se pudo restaurar: %@", error.message ?: error::class.simpleName)
            false
        }
    }

    suspend fun redeemCode(): Boolean {
        purchaseError = null
        return handle(billing.redeemCode())
    }

    private fun handle(outcome: PurchaseOutcome): Boolean = when (outcome) {
        PurchaseOutcome.Success -> true
        PurchaseOutcome.Cancelled -> false
        PurchaseOutcome.Pending -> {
            purchaseError = tr("La compra quedo pendiente de aprobacion (ej. control parental).")
            false
        }
        PurchaseOutcome.Unverified -> {
            purchaseError = tr("No se pudo verificar la compra.")
            false
        }
        PurchaseOutcome.NotAvailable -> {
            purchaseError = NOT_AVAILABLE_MESSAGE
            false
        }
    }

    /** Solo para las capturas: deja la tienda en "cargando". */
    internal fun previewLoading() {
        products.clear()
        isLoadingProduct = true
    }

    companion object {
        /** Texto propio de Android mientras no haya Google Play Billing. */
        val NOT_AVAILABLE_MESSAGE get() = tr("Las suscripciones desde Android todavía no están disponibles. Pronto podrás suscribirte desde Google Play.")

        private val priceLocale: Locale get() = AppLanguage.current.formattingLocale

        /** `price.formatted(product.priceFormatStyle)`: "$4.99". */
        fun formattedPrice(price: BigDecimal, currencyCode: String): String {
            val format = NumberFormat.getCurrencyInstance(priceLocale)
            runCatching { format.currency = Currency.getInstance(currencyCode) }
            return format.format(price)
        }

        fun formattedPrice(product: BillingProduct): String = formattedPrice(product.price, product.currencyCode)

        /** Equivalente mensual del anual (total / 12); el mensual, tal cual. */
        fun monthlyEquivalentPrice(product: BillingProduct): String =
            if (product.period.unit == BillingPeriod.Unit.Year) {
                formattedPrice(product.price.divide(BigDecimal(12), 2, RoundingMode.HALF_EVEN), product.currencyCode)
            } else {
                formattedPrice(product)
            }

        /** "Ahorras $9.89 al año (17%)": el anual contra pagar 12 meses sueltos. */
        fun annualSavingsText(annual: BillingProduct, monthly: BillingProduct): String? {
            val twelveMonths = monthly.price.multiply(BigDecimal(12))
            val saved = twelveMonths.subtract(annual.price)
            if (saved.signum() <= 0 || twelveMonths.signum() <= 0) return null
            val percent = Math.round(saved.toDouble() / twelveMonths.toDouble() * 100).toInt()
            return tr("Ahorras %@ al año (%@)", formattedPrice(saved, annual.currencyCode), "$percent%")
        }

        fun formattedPeriod(period: BillingPeriod): String {
            val v = period.value
            return when (period.unit) {
                BillingPeriod.Unit.Day -> if (v == 1) tr("1 día") else tr("%@ días", v)
                BillingPeriod.Unit.Week -> if (v == 1) tr("1 semana") else tr("%@ semanas", v)
                BillingPeriod.Unit.Month -> if (v == 1) tr("1 mes") else tr("%@ meses", v)
                BillingPeriod.Unit.Year -> if (v == 1) tr("1 año") else tr("%@ años", v)
            }
        }
    }
}
