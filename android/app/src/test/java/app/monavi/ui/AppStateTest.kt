package app.monavi.ui

import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.MonAviStores
import app.monavi.core.PrimaryAccount
import app.monavi.core.savings.SavingsAutomation
import app.monavi.data.model.AppFlags
import app.monavi.data.model.EntitlementRow
import app.monavi.data.model.ProfileStatusRow
import app.monavi.data.model.SubscriptionStatus
import app.monavi.features.onboarding.AppCountryLocal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AppStateTest {
    private class FakeRootBackend : RootBackend {
        val events = MutableSharedFlow<SessionEvent>(replay = 1)
        var mfaRequired = false
        var entitlement: EntitlementRow? = null
        var entitlementError: Throwable? = null
        var status: ProfileStatusRow? = ProfileStatusRow(onboardingCompletedAt = Instant.parse("2026-01-01T00:00:00Z"), country = "PA", language = "es")
        var statusError: Throwable? = null
        var colombia = false
        val calls = mutableListOf<String>()

        override fun sessionEvents(): Flow<SessionEvent> = events
        override suspend fun isMfaChallengeRequired() = mfaRequired
        override suspend fun fetchEntitlement(): EntitlementRow? {
            calls += "entitlement"
            entitlementError?.let { throw it }
            return entitlement
        }
        override suspend fun fetchAppFlags() = AppFlags(colombia)
        override suspend fun fetchStatus(userId: String): ProfileStatusRow? {
            calls += "status:$userId"
            statusError?.let { throw it }
            return status
        }
        override suspend fun saveLanguagePreference(userId: String, language: String) { calls += "language:$language" }
        override suspend fun signOut() { calls += "signOut" }
        override suspend fun signOutLocal() { calls += "signOutLocal" }
    }

    private val backend = FakeRootBackend()
    private var savedCountry = AppCountryLocal.PANAMA

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        savedCountry = AppCountryLocal.current
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
        AppCountryLocal.current = savedCountry
        AppCountryLocal.colombiaEnabled = false
    }

    private fun inputs(
        loading: Boolean = false,
        signedIn: Boolean = true,
        holding: Boolean = false,
        mfa: MfaStatus = MfaStatus.Satisfied,
        onboarding: OnboardingStatus = OnboardingStatus.Completed,
        subscription: SubscriptionStatus = SubscriptionStatus.Active(null),
        checking: Boolean = false,
    ) = RootInputs(loading, signedIn, holding, mfa, onboarding, subscription, checking)

    @Test fun resolvesScreensInIosOrder() {
        assertEquals(RootScreen.Loading, resolveRootScreen(inputs(loading = true)))
        assertEquals(RootScreen.Auth, resolveRootScreen(inputs(signedIn = false)))
        assertEquals(RootScreen.Auth, resolveRootScreen(inputs(holding = true)))
        assertEquals(RootScreen.Loading, resolveRootScreen(inputs(mfa = MfaStatus.Unknown)))
        assertEquals(RootScreen.MfaChallenge, resolveRootScreen(inputs(mfa = MfaStatus.ChallengeRequired, onboarding = OnboardingStatus.Pending)))
        assertEquals(RootScreen.Loading, resolveRootScreen(inputs(onboarding = OnboardingStatus.Unknown)))
        assertEquals(RootScreen.LoadFailed, resolveRootScreen(inputs(onboarding = OnboardingStatus.Failed)))
        // El onboarding va antes del paywall.
        assertEquals(RootScreen.Onboarding, resolveRootScreen(inputs(onboarding = OnboardingStatus.Pending, subscription = SubscriptionStatus.None)))
        assertEquals(RootScreen.Loading, resolveRootScreen(inputs(subscription = SubscriptionStatus.Unknown, checking = true)))
        assertEquals(RootScreen.Paywall, resolveRootScreen(inputs(subscription = SubscriptionStatus.Unknown)))
        assertEquals(RootScreen.Paywall, resolveRootScreen(inputs(subscription = SubscriptionStatus.None)))
        assertEquals(RootScreen.Dashboard, resolveRootScreen(inputs()))
    }

    @Test fun signedInWithTrialGoesToDashboard() = runTest {
        backend.entitlement = EntitlementRow(status = "active", productId = "app.monavi.sub.pro.annual", isTrial = true)
        val state = AppState(backend)
        assertEquals(RootScreen.Loading, state.screen)
        backend.events.emit(SessionEvent.SignedIn("u1"))
        assertEquals(RootScreen.Dashboard, state.screen)
        assertTrue(state.isInFreeTrial)
        assertEquals("app.monavi.sub.pro.annual", state.entitlementProductId)
        assertEquals(listOf("entitlement", "status:u1"), backend.calls)

        // El token se renueva: no se vuelve a cargar todo.
        backend.events.emit(SessionEvent.SignedIn("u1"))
        assertEquals(2, backend.calls.size)

        backend.events.emit(SessionEvent.SignedOut)
        assertEquals(RootScreen.Auth, state.screen)
        assertFalse(state.isInFreeTrial)
    }

    @Test fun pendingOnboardingThenPaywall() = runTest {
        backend.status = ProfileStatusRow(onboardingCompletedAt = null, country = null, language = "en")
        val state = AppState(backend)
        backend.events.emit(SessionEvent.SignedIn("u1"))
        assertEquals(RootScreen.Onboarding, state.screen)
        assertTrue("language:es" in backend.calls)
        state.markOnboardingCompleted()
        assertEquals(RootScreen.Paywall, state.screen)
    }

    @Test fun mfaChallengeFirst() = runTest {
        backend.mfaRequired = true
        val state = AppState(backend)
        backend.events.emit(SessionEvent.SignedIn("u1"))
        assertEquals(RootScreen.MfaChallenge, state.screen)
        backend.mfaRequired = false
        state.refreshMFAStatus()
        assertEquals(RootScreen.Paywall, state.screen)
    }

    @Test fun offlineShowsStartupErrorAndRetryRecovers() = runTest {
        backend.statusError = java.io.IOException("offline")
        backend.entitlementError = java.io.IOException("offline")
        val state = AppState(backend)
        backend.events.emit(SessionEvent.SignedIn("u1"))
        assertEquals(RootScreen.LoadFailed, state.screen)
        assertEquals(SubscriptionStatus.Unknown, state.subscriptionStatus)

        backend.statusError = null
        backend.entitlementError = null
        backend.entitlement = EntitlementRow(status = "active")
        state.retryLoading()
        assertEquals(RootScreen.Dashboard, state.screen)
    }

    @Test fun deletedAccountIsDiscarded() = runTest {
        backend.status = null
        val state = AppState(backend)
        backend.events.emit(SessionEvent.SignedIn("u1"))
        assertTrue("signOutLocal" in backend.calls)
        assertNull(state.currentUserId)
        assertEquals(RootScreen.Auth, state.screen)
    }

    @Test fun countryAndFlags() = runTest {
        backend.colombia = true
        backend.status = ProfileStatusRow(onboardingCompletedAt = Instant.parse("2026-01-01T00:00:00Z"), country = "CO", language = "es")
        val state = AppState(backend)
        backend.events.emit(SessionEvent.SignedIn("u1"))
        assertTrue(state.offersCountryChoice)
        assertEquals(AppCountryLocal.COLOMBIA, state.country)
        assertEquals(AppCountryLocal.COLOMBIA, AppCountryLocal.current)
        state.signOut()
        assertEquals(AppCountryLocal.PANAMA, state.country)
        assertTrue("signOut" in backend.calls)
    }

    @Test fun holdingAuthScreenKeepsAuth() = runTest {
        val state = AppState(backend)
        state.holdAuthScreen(true)
        backend.events.emit(SessionEvent.SignedIn("u1"))
        assertEquals(RootScreen.Auth, state.screen)
        state.holdAuthScreen(false)
        assertEquals(RootScreen.Paywall, state.screen)
    }

    @Test fun primaryAccountComesFromProfileAndStartFreshClearsLocalData() = runTest {
        val saved = MonAviStores.standard
        val store = InMemoryKeyValueStore()
        MonAviStores.standard = store
        try {
            backend.status = ProfileStatusRow(onboardingCompletedAt = null, country = "PA", language = "es", primaryAccountId = "acc-1")
            val state = AppState(backend)
            backend.events.emit(SessionEvent.SignedIn("u1"))
            assertEquals("acc-1", PrimaryAccount.id)

            store.putString("monavi.debtExtraPayment", "50")
            store.putString(SavingsAutomation.pendingKey("u1"), "3.40")
            store.putString(SavingsAutomation.ROUND_UP_GOAL_KEY, "g1")
            store.putString("monavi.savingsChallenges.U1", "{}")
            store.putString("monavi.emergencyGoalId.U1", "g0")
            store.putString(SavingsAutomation.PAY_YOURSELF_FIRST_KEY, "false")
            state.startFreshOnThisDevice()

            assertNull(PrimaryAccount.id)
            for (key in listOf("monavi.debtExtraPayment", SavingsAutomation.pendingKey("u1"), SavingsAutomation.ROUND_UP_GOAL_KEY,
                "monavi.savingsChallenges.U1", "monavi.emergencyGoalId.U1")) {
                assertNull(key, store.getString(key))
            }
            // Las preferencias de la persona (no de la cuenta) se quedan, como en iOS.
            assertEquals("false", store.getString(SavingsAutomation.PAY_YOURSELF_FIRST_KEY))
        } finally {
            MonAviStores.standard = saved
        }
    }
}
