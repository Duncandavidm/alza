package app.monavi.features

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import app.monavi.data.model.NewAccount
import app.monavi.data.model.NewBudget
import app.monavi.data.model.NewDebt
import app.monavi.data.model.NewRecurringTransaction
import app.monavi.data.model.NewSavingsGoal
import app.monavi.data.model.OnboardingProfileUpdate
import app.monavi.data.model.RiskTolerance
import app.monavi.features.auth.AuthScreen
import app.monavi.features.auth.AuthViewModel
import app.monavi.features.auth.EmailVerificationContent
import app.monavi.features.auth.EmailVerificationModel
import app.monavi.features.auth.FakeAuthGateway
import app.monavi.features.auth.PasswordResetContent
import app.monavi.features.auth.PasswordResetModel
import app.monavi.features.auth.SheetPreviewFrame
import app.monavi.features.onboarding.AccountDraft
import app.monavi.features.onboarding.AppCountryLocal
import app.monavi.features.onboarding.BudgetDraft
import app.monavi.features.onboarding.CustomFixedItemDraft
import app.monavi.features.onboarding.DebtDraft
import app.monavi.features.onboarding.OnboardingBackend
import app.monavi.features.onboarding.OnboardingCelebration
import app.monavi.features.onboarding.OnboardingScreen
import app.monavi.features.onboarding.OnboardingViewModel
import app.monavi.features.paywall.BillingGateway
import app.monavi.features.paywall.BillingProduct
import app.monavi.features.paywall.PaywallScreen
import app.monavi.features.paywall.PaywallStore
import app.monavi.features.paywall.PurchaseOutcome
import app.monavi.features.paywall.StubBillingGateway
import app.monavi.features.security.BiometricLock
import app.monavi.features.security.BiometricLockScreen
import app.monavi.features.security.MFAChallengeModel
import app.monavi.features.security.MFAChallengeScreen
import app.monavi.features.security.SecuritySettingsScreen
import app.monavi.ui.StartupErrorScreen
import app.monavi.ui.theme.MonAviTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * Capturas del grupo A (entrar, seguridad, onboarding y paywall) a 393×852 dp,
 * el tamaño del iPhone de referencia. Se guardan en android/screenshots-a/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class GroupAScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val outputDir: File
        get() {
            val base = System.getProperty("roborazzi.output.dir")?.let { File(it).parentFile } ?: File("..")
            return base.resolve("screenshots-a").apply { mkdirs() }
        }

    private fun shot(name: String, advanceMs: Long = 400, dark: Boolean = false, content: @Composable () -> Unit) {
        AppCountryLocal.current = AppCountryLocal.PANAMA
        compose.mainClock.autoAdvance = false
        compose.setContent { MonAviTheme(darkTheme = dark) { content() } }
        compose.mainClock.advanceTimeBy(advanceMs + 16)
        compose.onRoot().captureRoboImage(File(outputDir, "$name.png").path)
    }

    // MARK: - Entrar

    @Test fun auth_signIn() = shot("a01_entrar") {
        AuthScreen(onHoldAuthScreen = {}, viewModel = remember { AuthViewModel(FakeAuthGateway()) }, animateAppearance = false)
    }

    @Test fun auth_signInError() = shot("a02_entrar_error") {
        val vm = remember { AuthViewModel(FakeAuthGateway()) }.apply {
            email = "ana@correo.com"
            password = "secreta12"
            errorMessage = "No se pudo iniciar sesión: Invalid login credentials"
        }
        AuthScreen(onHoldAuthScreen = {}, viewModel = vm, animateAppearance = false)
    }

    @Test fun auth_signUp() = shot("a03_crear_cuenta") {
        val vm = remember { AuthViewModel(FakeAuthGateway()) }.apply {
            toggleMode()
            email = "ana@correo.com"
            password = "nueva1234"
        }
        AuthScreen(onHoldAuthScreen = {}, viewModel = vm, animateAppearance = false)
    }

    @Test fun auth_signingIn() = shot("a04_entrando", advanceMs = 1200) {
        val gateway = object : app.monavi.features.auth.AuthGateway by FakeAuthGateway() {
            override suspend fun signIn(email: String, password: String) = awaitCancellation()
        }
        val vm = remember {
            AuthViewModel(gateway).apply {
                email = "ana@correo.com"
                password = "secreta12"
                submitEmailForm()
            }
        }
        AuthScreen(onHoldAuthScreen = {}, viewModel = vm, animateAppearance = false)
    }

    @Composable
    private fun resetModel(configure: PasswordResetModel.() -> Unit): PasswordResetModel {
        val scope = rememberCoroutineScope()
        return remember { PasswordResetModel("ana@correo.com", scope, FakeAuthGateway()).apply(configure) }
    }

    @Test fun reset_email() = shot("a05_recuperar_correo") {
        val model = resetModel {}
        SheetPreviewFrame { PasswordResetContent(model, onCancel = {}) }
    }

    @Test fun reset_code() = shot("a06_recuperar_codigo") {
        val model = resetModel {
            previewState(PasswordResetModel.Step.Reset, sentTo = "ana@correo.com", code = "123456")
            newPassword = "nueva1234"
            confirmPassword = "nueva1234"
        }
        SheetPreviewFrame { PasswordResetContent(model, onCancel = {}) }
    }

    @Test fun reset_twoFactor() = shot("a07_recuperar_2_pasos") {
        val model = resetModel { previewState(PasswordResetModel.Step.TwoFactor, sentTo = "ana@correo.com", verified = true) }
        SheetPreviewFrame { PasswordResetContent(model, onCancel = {}) }
    }

    @Test fun reset_done() = shot("a08_recuperar_listo") {
        val model = resetModel { previewState(PasswordResetModel.Step.Done, sentTo = "ana@correo.com", verified = true) }
        SheetPreviewFrame { PasswordResetContent(model, onCancel = {}) }
    }

    @Test fun emailVerification() = shot("a09_verificar_correo") {
        val scope = rememberCoroutineScope()
        val model = remember { EmailVerificationModel(scope, FakeAuthGateway()).apply { previewState("ana@correo.com", cooldown = 42) } }
        SheetPreviewFrame { EmailVerificationContent(model, onCancel = {}) }
    }

    // MARK: - Seguridad

    private fun lock(enabled: Boolean, kind: BiometricLock.Kind = BiometricLock.Kind.Fingerprint): BiometricLock {
        val store = object : BiometricLock.Store {
            var value: Boolean? = enabled
            override fun enabled() = value
            override fun setEnabled(value: Boolean) {
                this.value = value
            }
        }
        return BiometricLock(store, { kind })
    }

    @Test fun mfaChallenge() = shot("s01_verificacion_2_pasos") {
        MFAChallengeScreen(onVerified = {}, onSignOut = {}, model = remember { MFAChallengeModel(FakeAuthGateway()).apply { code = "123" } })
    }

    @Test fun mfaChallengeError() = shot("s02_verificacion_2_pasos_error") {
        val model = remember {
            MFAChallengeModel(FakeAuthGateway()).apply {
                code = "123456"
                errorMessage = "El código no es correcto. Revisa tu app de autenticación e inténtalo de nuevo."
            }
        }
        MFAChallengeScreen(onVerified = {}, onSignOut = {}, model = model)
    }

    @Test fun biometricLock() = shot("s03_bloqueo_huella", advanceMs = 1200) {
        BiometricLockScreen(remember { lock(true) }, interactive = true, autoUnlock = false)
    }

    @Test fun securitySettingsOff() = shot("s04_ajustes_seguridad") {
        Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground).statusBarsPadding()) {
            SecuritySettingsScreen(lock = remember { lock(false) })
        }
    }

    @Test fun securitySettingsOnDark() = shot("s05_ajustes_seguridad_oscuro", dark = true) {
        Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground).statusBarsPadding()) {
            SecuritySettingsScreen(lock = remember { lock(true, BiometricLock.Kind.Face) })
        }
    }

    @Test fun startupError() = shot("s06_error_al_cargar", advanceMs = 1200) {
        StartupErrorScreen(onRetry = {}, onSignOut = {})
    }

    // MARK: - Onboarding

    private object NoBackend : OnboardingBackend {
        override suspend fun addAccount(new: NewAccount) = "a"
        override suspend fun addRecurring(new: NewRecurringTransaction) = Unit
        override suspend fun insertDebt(new: NewDebt) = Unit
        override suspend fun customCategoryNames() = emptyList<String>()
        override suspend fun addCustomCategory(name: String, emoji: String) = Unit
        override suspend fun insertBudget(new: NewBudget) = Unit
        override suspend fun completeOnboarding(userId: String, update: OnboardingProfileUpdate) = Unit
        override suspend fun insertSavingsGoal(new: NewSavingsGoal) = Unit
    }

    /** Respuestas de ejemplo: Ana, salario quincenal, luz y alquiler, una tarjeta. */
    private fun filledViewModel() = OnboardingViewModel(NoBackend) { LocalDate.of(2026, 12, 9) }.apply {
        fullName = "Ana"
        accountName = "Banco General"
        accountBalanceText = "850"
        hasFixedIncome = true
        fixedIncomeFrequency = app.monavi.features.onboarding.PayFrequency.BIWEEKLY
        fixedIncomeAmountText = "750"
        commonBills[0].isEnabled = true
        commonBills[0].amountText = "45"
        commonBills[0].dayOfMonth = 12
        commonBills[1].isEnabled = true
        commonBills[1].amountText = "450"
        subscriptions.add(CustomFixedItemDraft("Streaming", "12", 5))
        debts.add(
            DebtDraft("Tarjeta de crédito").apply {
                balanceText = "1200"
                creditLimitText = "2000"
                interestRateText = "24"
                minimumPaymentText = "60"
            },
        )
        hasSavings = true
        savingsAmountText = "1500"
        savingsNote = "Plazo fijo"
        savingsLocked = true
        savingsAvailableOn = LocalDate.of(2027, 12, 1)
        riskTolerance = RiskTolerance.MEDIO
        shortTermGoals[0].text = "Fondo de emergencia"
        shortTermGoals[0].amountText = "1200"
    }

    private fun onboarding(name: String, step: Int, filled: Boolean = true, offersCountry: Boolean = false, configure: OnboardingViewModel.() -> Unit = {}) =
        shot(name, advanceMs = 800) {
            val vm = remember { (if (filled) filledViewModel() else OnboardingViewModel(NoBackend) { LocalDate.of(2026, 12, 9) }).apply(configure) }
            OnboardingScreen(
                userId = "u1",
                offersCountryChoice = offersCountry,
                onApplyCountry = {},
                onStartFresh = {},
                onCompleted = {},
                viewModel = vm,
                initialStep = step,
                animateAppearance = false,
            )
        }

    @Test fun onboarding00() = onboarding("o00_bienvenida", 0, filled = false)
    @Test fun onboarding00Country() = onboarding("o00b_bienvenida_pais", 0, offersCountry = true) {
        AppCountryLocal.colombiaEnabled = true
    }
    @Test fun onboarding01() = onboarding("o01_sobre_ti", 1, filled = false)
    @Test fun onboarding02() = onboarding("o02_cuentas", 2) { extraAccounts.add(AccountDraft("Efectivo", "60")) }
    @Test fun onboarding03() = onboarding("o03_ingreso_fijo", 3)
    @Test fun onboarding04() = onboarding("o04_ingresos_extra", 4) { hasVariableIncome = true }
    @Test fun onboarding05() = onboarding("o05_pagos_del_mes", 5)
    @Test fun onboarding06() = onboarding("o06_suscripciones", 6)
    @Test fun onboarding07() = onboarding("o07_otros_pagos", 7, filled = false)
    @Test fun onboarding08() = onboarding("o08_deudas", 8)
    @Test fun onboarding09() = onboarding("o09_ahorros", 9)
    @Test fun onboarding10() = onboarding("o10_riesgo", 10)
    @Test fun onboarding11() = onboarding("o11_metas_corto", 11)
    @Test fun onboarding12() = onboarding("o12_metas_largo", 12, filled = false)
    @Test fun onboarding13() = onboarding("o13_presupuestos", 13) {
        budgets.add(BudgetDraft.custom().apply { name = "Mascotas" })
    }
    @Test fun onboarding14() = onboarding("o14_atajos", 14)
    @Test fun onboarding15() = onboarding("o15_foto_financiera", 15)
    @Test fun onboarding15Dark() = shot("o15b_foto_financiera_oscuro", advanceMs = 800, dark = true) {
        OnboardingScreen("u1", false, {}, {}, {}, viewModel = remember { filledViewModel() }, initialStep = 15, animateAppearance = false)
    }

    @Test fun onboardingCelebration() = shot("o16_fiesta", advanceMs = 1500) {
        OnboardingCelebration(name = "Ana", onStart = {}, animate = false)
    }

    // MARK: - Paywall

    @Test fun paywall() = shot("p01_paywall", advanceMs = 800) {
        val store = remember { PaywallStore(StubBillingGateway).also { runBlocking { it.loadProduct() } } }
        PaywallScreen(userId = "u1", onEntitlementMayHaveChanged = {}, onSignOut = {}, store = store, animateAppearance = false, loadOnAppear = false)
    }

    @Test fun paywallMonthlyDark() = shot("p02_paywall_mensual_oscuro", advanceMs = 800, dark = true) {
        val store = remember { PaywallStore(StubBillingGateway).also {
            runBlocking {
                it.loadProduct()
                it.selectPlan(app.monavi.features.paywall.SubscriptionPlan.Monthly)
            }
        } }
        PaywallScreen(userId = "u1", onEntitlementMayHaveChanged = {}, onSignOut = {}, store = store, animateAppearance = false, loadOnAppear = false)
    }

    @Test fun paywallLoading() = shot("p03_paywall_cargando", advanceMs = 800) {
        val store = remember { PaywallStore(StubBillingGateway).also { it.previewLoading() } }
        PaywallScreen(userId = "u1", onEntitlementMayHaveChanged = {}, onSignOut = {}, store = store, animateAppearance = false, loadOnAppear = false)
    }

    @Test fun paywallFailed() = shot("p04_paywall_sin_productos", advanceMs = 800) {
        val empty = object : BillingGateway {
            override suspend fun loadProducts() = emptyList<BillingProduct>()
            override suspend fun isEligibleForFreeTrial(product: BillingProduct) = false
            override suspend fun purchase(product: BillingProduct, userId: String) = PurchaseOutcome.NotAvailable
            override suspend fun restore() = PurchaseOutcome.NotAvailable
            override suspend fun redeemCode() = PurchaseOutcome.NotAvailable
        }
        val store = remember { PaywallStore(empty).also { runBlocking { it.loadProduct() } } }
        PaywallScreen(userId = "u1", onEntitlementMayHaveChanged = {}, onSignOut = {}, store = store, animateAppearance = false, loadOnAppear = false)
    }

    @Test fun paywallNotAvailable() = shot("p05_paywall_compra_no_disponible", advanceMs = 800) {
        val store = remember { PaywallStore(StubBillingGateway).also {
            runBlocking {
                it.loadProduct()
                it.purchase("u1")
            }
        } }
        PaywallScreen(userId = "u1", onEntitlementMayHaveChanged = {}, onSignOut = {}, store = store, animateAppearance = false, loadOnAppear = false)
    }
}
