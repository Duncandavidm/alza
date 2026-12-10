package app.monavi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.monavi.core.MonAviStores
import app.monavi.core.PrimaryAccount
import app.monavi.core.bankalerts.DetectedMovementStore
import app.monavi.core.savings.EmergencyFund
import app.monavi.core.savings.SavingsAutomation
import app.monavi.core.savings.SavingsChallengeStore
import app.monavi.data.Backend
import app.monavi.data.model.AppFlags
import app.monavi.data.model.EntitlementRow
import app.monavi.data.model.ProfileStatusRow
import app.monavi.data.model.SubscriptionStatus
import app.monavi.data.repo.AuthRepository
import app.monavi.data.repo.IncomeVerificationRepository
import app.monavi.system.device.DeviceIdentity
import app.monavi.data.repo.ProfileRepository
import app.monavi.features.auth.SupabaseAuthGateway
import app.monavi.system.widgets.MonAviWidgets
import app.monavi.core.AppCountry
import app.monavi.core.i18n.AppLanguage
import kotlinx.coroutines.delay
import app.monavi.system.reminders.Reminders
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// Estado de la raíz (App/AppState.swift): sesión, verificación en 2 pasos,
// suscripción y onboarding, para decidir qué pantalla toca (RootView.swift).

enum class OnboardingStatus { Unknown, Pending, Completed, Failed }

enum class MfaStatus { Unknown, Satisfied, ChallengeRequired }

/** `RootView.Screen`. */
enum class RootScreen { Loading, Auth, MfaChallenge, Onboarding, Paywall, Dashboard, LoadFailed }

/** Lo que mira RootView para elegir pantalla. */
data class RootInputs(
    val isLoadingSession: Boolean,
    val isSignedIn: Boolean,
    val isHoldingAuthScreen: Boolean,
    val mfa: MfaStatus,
    val onboarding: OnboardingStatus,
    val subscription: SubscriptionStatus,
    val isCheckingSubscription: Boolean,
)

/**
 * `RootView.screen`: todos los "todavía no se sabe" caen en Loading, así la
 * misma pantalla de carga se queda mientras se resuelve sesión → 2 pasos →
 * onboarding → suscripción.
 */
fun resolveRootScreen(input: RootInputs): RootScreen = with(input) {
    when {
        isLoadingSession -> RootScreen.Loading
        !isSignedIn || isHoldingAuthScreen -> RootScreen.Auth
        mfa == MfaStatus.Unknown -> RootScreen.Loading
        mfa == MfaStatus.ChallengeRequired -> RootScreen.MfaChallenge
        onboarding == OnboardingStatus.Unknown -> RootScreen.Loading
        onboarding == OnboardingStatus.Failed -> RootScreen.LoadFailed
        onboarding == OnboardingStatus.Pending -> RootScreen.Onboarding
        // Mientras se consulta la suscripción no se muestra el paywall (no
        // "parpadea" antes de la app). Si la consulta falla: paywall.
        subscription == SubscriptionStatus.Unknown && isCheckingSubscription -> RootScreen.Loading
        !subscription.isEntitled -> RootScreen.Paywall
        else -> RootScreen.Dashboard
    }
}

/** Eventos de sesión ya traducidos (para probar AppState sin Supabase). */
sealed interface SessionEvent {
    data object Loading : SessionEvent
    data class SignedIn(val userId: String) : SessionEvent
    data object SignedOut : SessionEvent
}

/** Lo que la raíz le pide al servidor. */
interface RootBackend {
    fun sessionEvents(): Flow<SessionEvent>
    suspend fun isMfaChallengeRequired(): Boolean
    suspend fun fetchEntitlement(): EntitlementRow?
    suspend fun fetchAppFlags(): AppFlags
    suspend fun fetchStatus(userId: String): ProfileStatusRow?
    suspend fun saveLanguagePreference(userId: String, language: String)
    /** Revisión de muchas cuentas en el mismo teléfono (register_device, 0100). Mejor esfuerzo. */
    suspend fun registerDevice() {}
    suspend fun signOut()
    suspend fun signOutLocal()
}

object SupabaseRootBackend : RootBackend {
    override fun sessionEvents(): Flow<SessionEvent> = Backend.client.auth.sessionStatus.map { status ->
        when (status) {
            is SessionStatus.Initializing -> SessionEvent.Loading
            is SessionStatus.Authenticated -> status.session.user?.id?.let { SessionEvent.SignedIn(it) } ?: SessionEvent.SignedOut
            // Sin conexión al renovar: se sigue con la sesión guardada, como
            // iOS; si no carga, la pantalla de error ofrece "Cerrar sesión".
            is SessionStatus.RefreshFailure -> Backend.userId?.let { SessionEvent.SignedIn(it) } ?: SessionEvent.SignedOut
            is SessionStatus.NotAuthenticated -> SessionEvent.SignedOut
        }
    }

    override suspend fun isMfaChallengeRequired() = SupabaseAuthGateway.isMfaChallengeRequired()
    override suspend fun fetchEntitlement() = ProfileRepository.fetchEntitlement()
    override suspend fun fetchAppFlags() = ProfileRepository.fetchAppFlags()
    override suspend fun fetchStatus(userId: String) = ProfileRepository.fetchStatus(userId)
    override suspend fun saveLanguagePreference(userId: String, language: String) = ProfileRepository.saveLanguagePreference(userId, language)
    override suspend fun registerDevice() {
        DeviceIdentity.id?.let { IncomeVerificationRepository.registerDevice(it) }
    }
    override suspend fun signOut() = AuthRepository.signOut()
    override suspend fun signOutLocal() = AuthRepository.signOutLocal()
}

class AppState(private val backend: RootBackend = SupabaseRootBackend) : ViewModel() {
    var isLoadingSession by mutableStateOf(true)
        private set
    var currentUserId by mutableStateOf<String?>(null)
        private set
    var subscriptionStatus by mutableStateOf<SubscriptionStatus>(SubscriptionStatus.Unknown)
        private set
    var isCheckingSubscription by mutableStateOf(false)
        private set

    /** product_id de la suscripción que da el acceso (mensual o anual). */
    var entitlementProductId by mutableStateOf<String?>(null)
        private set

    /** En prueba gratis: descuentos, bonos y canjes en gris (0096/0097). */
    var isInFreeTrial by mutableStateOf(false)
        private set
    var onboardingStatus by mutableStateOf(OnboardingStatus.Unknown)
        private set
    var mfaStatus by mutableStateOf(MfaStatus.Unknown)
        private set

    /** true mientras la hoja de recuperar contraseña está abierta (la sesión llega antes de la clave nueva). */
    var isHoldingAuthScreen by mutableStateOf(false)
        private set
    var country by mutableStateOf(AppCountry.current)
        private set
    var offersCountryChoice by mutableStateOf(AppCountry.available.size > 1)
        private set

    val isSignedIn: Boolean get() = currentUserId != null

    val screen: RootScreen
        get() = resolveRootScreen(
            RootInputs(
                isLoadingSession = isLoadingSession,
                isSignedIn = isSignedIn,
                isHoldingAuthScreen = isHoldingAuthScreen,
                mfa = mfaStatus,
                onboarding = onboardingStatus,
                subscription = subscriptionStatus,
                isCheckingSubscription = isCheckingSubscription,
            ),
        )

    init {
        viewModelScope.launch {
            backend.sessionEvents().collect { handle(it) }
        }
    }

    internal suspend fun handle(event: SessionEvent) {
        when (event) {
            SessionEvent.Loading -> isLoadingSession = true
            is SessionEvent.SignedIn -> {
                val isNewUser = currentUserId != event.userId
                currentUserId = event.userId
                isLoadingSession = false
                // Supabase vuelve a emitir Authenticated al renovar el token:
                // solo se recarga todo con una sesión nueva.
                if (isNewUser) {
                    refreshMFAStatus()
                    refreshSubscriptionStatus()
                    refreshOnboardingStatus()
                }
            }
            SessionEvent.SignedOut -> {
                currentUserId = null
                isLoadingSession = false
                subscriptionStatus = SubscriptionStatus.None
                entitlementProductId = null
                isInFreeTrial = false
                onboardingStatus = OnboardingStatus.Unknown
                mfaStatus = MfaStatus.Unknown
            }
        }
    }

    fun holdAuthScreen(hold: Boolean) {
        isHoldingAuthScreen = hold
    }

    suspend fun signOut() {
        // TODO(etapa 3): PushTokenService.removeCurrentToken() antes de cerrar sesión (la RLS pide al
        // dueño). No está en core: sin FCM todavía, no hay token que borrar.
        backend.signOut()
        clearLocalAccountData()
    }

    /** Cambia el país (y la moneda) en este teléfono. No convierte montos. */
    fun applyCountry(newCountry: AppCountry) {
        AppCountry.current = newCountry
        if (country != newCountry) {
            country = newCountry
            // Los widgets muestran los montos en la moneda del país.
            MonAviWidgets.reloadAll()
        }
    }

    /** Empieza el onboarding: lo que este teléfono guardó de antes se borra. */
    fun startFreshOnThisDevice() {
        // NotificationManager.removeAllScheduled(): nada de lo programado antes debe llegar.
        Reminders.removeAllScheduled()
        PrimaryAccount.cache(null)
        DetectedMovementStore().clearAll()
        MonAviStores.standard.remove(DEBT_EXTRA_PAYMENT_KEY)
        // DayWidgetSnapshot.clear() + BudgetWidgetSnapshot.clear(): los widgets vuelven a vacío.
        MonAviWidgets.clear()
        currentUserId?.let { userId ->
            EmergencyFund.clearLocal(userId)
            // SavingsAutomation.clearLocal(userId) de iOS: el redondeo juntado y su meta.
            MonAviStores.standard.remove(SavingsAutomation.pendingKey(userId))
            MonAviStores.standard.remove(SavingsAutomation.ROUND_UP_GOAL_KEY)
            SavingsChallengeStore.clear(userId)
        }
    }

    private fun clearLocalAccountData() {
        AppCountry.current = AppCountry.PANAMA
        PrimaryAccount.cache(null)
        country = AppCountry.current
        // Los widgets ("Tu día", presupuestos) no siguen mostrando la cuenta anterior.
        MonAviWidgets.clear()
        DetectedMovementStore().clearAll()
        // Solo Android: al cerrar sesión no deben llegar los avisos de esta cuenta (iOS los borra
        // al empezar de cero; aquí también al salir, por si entra otra persona).
        Reminders.removeAllScheduled()
    }

    /** La sesión guardada es de una cuenta que ya no existe: se descarta solo aquí. */
    private suspend fun discardDeadSession() {
        runCatching { backend.signOutLocal() }
        clearLocalAccountData()
        currentUserId = null
        onboardingStatus = OnboardingStatus.Unknown
        mfaStatus = MfaStatus.Unknown
        subscriptionStatus = SubscriptionStatus.None
        entitlementProductId = null
        isInFreeTrial = false
    }

    /** "Reintentar" de la pantalla de error de arranque. */
    suspend fun retryLoading() {
        onboardingStatus = OnboardingStatus.Unknown
        refreshMFAStatus()
        refreshSubscriptionStatus()
        refreshOnboardingStatus()
    }

    /** RPC get_entitlement_status: el acceso efectivo y si está en prueba gratis. */
    suspend fun refreshSubscriptionStatus() {
        if (currentUserId == null) {
            subscriptionStatus = SubscriptionStatus.None
            entitlementProductId = null
            isInFreeTrial = false
            return
        }
        isCheckingSubscription = true
        try {
            val row = backend.fetchEntitlement()
            if (row != null) {
                subscriptionStatus = SubscriptionStatus.from(row.status, row.expiresAt)
                entitlementProductId = row.productId
                isInFreeTrial = row.isTrial && subscriptionStatus.isEntitled
            } else {
                subscriptionStatus = SubscriptionStatus.None
                entitlementProductId = null
                isInFreeTrial = false
            }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Throwable) {
            subscriptionStatus = SubscriptionStatus.Unknown
        } finally {
            isCheckingSubscription = false
        }
    }

    /** ¿La sesión tiene un factor TOTP pero sigue en AAL1? */
    suspend fun refreshMFAStatus() {
        if (currentUserId == null) {
            mfaStatus = MfaStatus.Unknown
            return
        }
        mfaStatus = if (runCatching { backend.isMfaChallengeRequired() }.getOrDefault(false)) MfaStatus.ChallengeRequired else MfaStatus.Satisfied
    }

    suspend fun refreshOnboardingStatus() {
        val userId = currentUserId ?: run {
            onboardingStatus = OnboardingStatus.Unknown
            return
        }
        refreshAppFlags()
        try {
            val row = backend.fetchStatus(userId)
            if (row == null) {
                discardDeadSession()
                return
            }
            val saved = AppCountry.fromRaw(row.country)
            if (saved != null && row.onboardingCompletedAt != null) applyCountry(saved)
            onboardingStatus = if (row.onboardingCompletedAt != null) OnboardingStatus.Completed else OnboardingStatus.Pending
            if (row.primaryAccountId != PrimaryAccount.id) PrimaryAccount.cache(row.primaryAccountId)
            // Revisión de muchas cuentas en el mismo teléfono (0100), una vez por sesión de la app.
            // DeviceCheck de iOS → Play Integrity: falta la cuenta de Play Console.
            if (!didRegisterDevice) {
                didRegisterDevice = true
                viewModelScope.launch { runCatching { backend.registerDevice() } }
            }
            // La IA, los avisos y los correos hablan en el idioma de la app.
            val language = AppLanguage.current.code
            if (row.language != language) backend.saveLanguagePreference(userId, language)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Throwable) {
            onboardingStatus = OnboardingStatus.Failed
        }
    }

    /** Banderas del panel (Colombia). Sin red se queda con lo último que se supo. */
    suspend fun refreshAppFlags() {
        runCatching { backend.fetchAppFlags() }.onSuccess { AppCountry.colombiaEnabled = it.colombiaEnabled ?: false }
        offersCountryChoice = AppCountry.available.size > 1
    }

    /** Sube al cambiar de idioma: la app completa se vuelve a armar (`.id(languageRevision)` de iOS). */
    private var didRegisterDevice = false

    var languageRevision by mutableStateOf(0)
        private set
    var isRestartingForLanguage by mutableStateOf(false)
        private set

    /** Ajustes > Idioma: la app se "reinicia" sola en el idioma nuevo (switchLanguage de iOS). */
    fun switchLanguage(language: AppLanguage) {
        if (language == AppLanguage.current) return
        isRestartingForLanguage = true
        AppLanguage.choose(language)
        MonAviWidgets.reloadAll()
        viewModelScope.launch {
            // profiles.language y los datos de Auth: la IA, los avisos del servidor y los correos.
            currentUserId?.let { runCatching { backend.saveLanguagePreference(it, language.code) } }
            delay(900)
            languageRevision += 1
            isRestartingForLanguage = false
        }
    }

    /** Al terminar el wizard: entra sin esperar otra consulta. */
    fun markOnboardingCompleted() {
        onboardingStatus = OnboardingStatus.Completed
    }

    companion object {
        /** La clave de `DebtsKeys.EXTRA_PAYMENT` (Deudas), que iOS borra al empezar de cero. */
        private const val DEBT_EXTRA_PAYMENT_KEY = "monavi.debtExtraPayment"
    }
}

/** La raíz para las pantallas que la necesiten (cerrar sesión, prueba gratis…). */
val LocalAppState = staticCompositionLocalOf<AppState?> { null }
