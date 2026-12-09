package app.monavi.features.paywall

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class PaywallStoreTest {
    @Test fun loadsStorekitPricesAndPrefersAnnual() = runTest {
        val store = PaywallStore(StubBillingGateway)
        store.loadProduct()
        assertEquals(SubscriptionPlan.Annual, store.selectedPlan)
        val annual = store.product(SubscriptionPlan.Annual)!!
        val monthly = store.product(SubscriptionPlan.Monthly)!!
        assertEquals("$49.99", PaywallStore.formattedPrice(annual))
        assertEquals("$4.99", PaywallStore.formattedPrice(monthly))
        assertEquals("$4.17", PaywallStore.monthlyEquivalentPrice(annual))
        assertEquals("Ahorras $9.89 al año (17%)", PaywallStore.annualSavingsText(annual, monthly))
        assertEquals("1 semana", store.freeTrialDurationText)
        assertNull(store.purchaseError)
    }

    @Test fun purchaseIsNotAvailableYet() = runTest {
        val store = PaywallStore(StubBillingGateway)
        store.loadProduct()
        assertFalse(store.purchase("user-1"))
        assertEquals(PaywallStore.NOT_AVAILABLE_MESSAGE, store.purchaseError)
        assertFalse(store.restore())
        assertEquals(PaywallStore.NOT_AVAILABLE_MESSAGE, store.purchaseError)
        assertFalse(store.isPurchasing)
    }

    @Test fun purchaseWithoutUserDoesNothing() = runTest {
        val store = PaywallStore(StubBillingGateway)
        store.loadProduct()
        assertFalse(store.purchase(null))
        assertNull(store.purchaseError)
    }

    @Test fun noProductsShowsIosMessage() = runTest {
        val empty = object : BillingGateway {
            override suspend fun loadProducts() = emptyList<BillingProduct>()
            override suspend fun isEligibleForFreeTrial(product: BillingProduct) = false
            override suspend fun purchase(product: BillingProduct, userId: String) = PurchaseOutcome.NotAvailable
            override suspend fun restore() = PurchaseOutcome.NotAvailable
            override suspend fun redeemCode() = PurchaseOutcome.NotAvailable
        }
        val store = PaywallStore(empty)
        store.loadProduct()
        assertEquals(true, store.purchaseError?.startsWith("No se encontraron los productos de suscripcion"))
    }

    @Test fun periodsAndNoSavingsWhenAnnualIsNotCheaper() {
        assertEquals("3 días", PaywallStore.formattedPeriod(BillingPeriod(3, BillingPeriod.Unit.Day)))
        assertEquals("1 mes", PaywallStore.formattedPeriod(BillingPeriod(1, BillingPeriod.Unit.Month)))
        val monthly = BillingProduct(SubscriptionPlan.Monthly, BigDecimal("4.99"), "USD", BillingPeriod(1, BillingPeriod.Unit.Month), null)
        val annual = BillingProduct(SubscriptionPlan.Annual, BigDecimal("80.00"), "USD", BillingPeriod(1, BillingPeriod.Unit.Year), null)
        assertNull(PaywallStore.annualSavingsText(annual, monthly))
    }
}
