package app.monavi.features.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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

@OptIn(ExperimentalCoroutinesApi::class)
class AuthModelsTest {
    private val gateway = FakeAuthGateway()

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
    }

    // AuthViewModel

    @Test fun signInRequiresEmailAndPassword() = runTest {
        val vm = AuthViewModel(gateway, clockMs = { 0 })
        vm.email = "ana"
        vm.password = "x"
        assertFalse(vm.isEmailFormValid)
        vm.submit()
        assertEquals("Escribe un correo valido.", vm.errorMessage)
        assertTrue(gateway.calls.isEmpty())

        vm.email = " ana@correo.com "
        assertTrue(vm.isEmailFormValid)
        vm.submit()
        assertEquals(listOf("signIn:ana@correo.com"), gateway.calls)
        assertNull(vm.errorMessage)
        assertTrue(vm.showsSignInOverlay)
    }

    @Test fun signUpEnforcesPolicyAndConfirmation() = runTest {
        val vm = AuthViewModel(gateway, clockMs = { 0 })
        vm.toggleMode()
        assertEquals(EmailAuthMode.SignUp, vm.emailAuthMode)
        vm.email = "ana@correo.com"
        vm.password = "corta"
        vm.submit()
        assertEquals("La contraseña debe tener al menos 8 caracteres.", vm.errorMessage)
        vm.password = "nueva1234"
        vm.confirmPassword = "nueva12345"
        vm.submit()
        assertEquals("Las contraseñas no coinciden.", vm.errorMessage)
        vm.confirmPassword = "nueva1234"
        vm.submit()
        assertEquals(listOf("signUp:ana@correo.com:es"), gateway.calls)
    }

    @Test fun signUpWithoutSessionAsksToConfirmEmail() = runTest {
        gateway.signUpReturnsSession = false
        val vm = AuthViewModel(gateway, clockMs = { 0 })
        vm.toggleMode()
        vm.email = "ana@correo.com"
        vm.password = "nueva1234"
        vm.confirmPassword = "nueva1234"
        vm.submit()
        assertEquals(EmailAuthMode.SignIn, vm.emailAuthMode)
        assertEquals("", vm.password)
        assertFalse(vm.showsSignInOverlay)
        assertTrue(vm.infoMessage!!.startsWith("Te mandamos un correo a ana@correo.com"))
    }

    @Test fun failedSignInHidesOverlayAfterMinimumTime() = runTest {
        gateway.signInError = IllegalStateException("Invalid login credentials")
        val vm = AuthViewModel(gateway, clockMs = { 0 })
        vm.email = "ana@correo.com"
        vm.password = "x"
        vm.submit()
        assertFalse(vm.showsSignInOverlay)
        assertEquals("No se pudo iniciar sesión: Invalid login credentials", vm.errorMessage)
        // El overlay se queda al menos 0.8 s (tiempo virtual de runTest).
        assertTrue(testScheduler.currentTime >= AuthViewModel.MINIMUM_OVERLAY_MS)
    }

    @Test fun leakedPasswordGetsSpecificMessage() = runTest {
        gateway.signInError = IllegalStateException("Password is known to be weak and easy to guess")
        val vm = AuthViewModel(gateway, clockMs = { 0 })
        vm.email = "ana@correo.com"
        vm.password = "x"
        vm.submit()
        assertTrue(vm.errorMessage!!.startsWith("Esa contraseña es muy común"))
    }

    // PasswordResetModel

    @Test fun resetFlowWithoutTwoFactor() = runTest {
        val model = PasswordResetModel("ana@correo.com", backgroundScope, gateway)
        model.sendCode()
        assertEquals(PasswordResetModel.Step.Reset, model.step)
        assertEquals("ana@correo.com", model.sentToEmail)
        assertEquals(60, model.cooldownRemaining)
        assertFalse(model.canResend)
        advanceTimeBy(60_500)
        assertEquals(0, model.cooldownRemaining)
        assertEquals("Reenviar código", model.resendTitle)

        model.codeChanged("12 34 56 78")
        assertEquals("123456", model.code)
        model.newPassword = "nueva1234"
        model.confirmPassword = "nueva1234"
        assertTrue(model.canSubmit)
        model.changePassword()
        assertEquals(PasswordResetModel.Step.Done, model.step)
        assertEquals(listOf("reset:ana@correo.com", "verifyRecovery:ana@correo.com:123456", "updatePassword"), gateway.calls)
        model.abandonIfIncomplete()
        assertFalse("signOutLocal" in gateway.calls)
    }

    @Test fun resetFlowWithTwoFactor() = runTest {
        gateway.mfaRequired = true
        val model = PasswordResetModel("ana@correo.com", backgroundScope, gateway)
        model.sendCode()
        model.codeChanged("123456")
        model.newPassword = "nueva1234"
        model.confirmPassword = "nueva1234"
        model.changePassword()
        assertEquals(PasswordResetModel.Step.TwoFactor, model.step)
        model.twoFactorCodeChanged("654321")
        testScheduler.runCurrent()
        assertEquals(PasswordResetModel.Step.Done, model.step)
        assertTrue("verifyMfa:factor-1:654321" in gateway.calls)
    }

    @Test fun wrongRecoveryCodeClearsIt() = runTest {
        gateway.verifyRecoveryError = IllegalStateException("Token has expired or is invalid otp_expired")
        val model = PasswordResetModel("ana@correo.com", backgroundScope, gateway)
        model.sendCode()
        model.codeChanged("123456")
        model.newPassword = "nueva1234"
        model.confirmPassword = "nueva1234"
        model.changePassword()
        assertEquals(PasswordResetModel.Step.Reset, model.step)
        assertEquals("", model.code)
        assertEquals("El código es incorrecto o ya venció. Revísalo o pide uno nuevo.", model.errorMessage)
    }

    @Test fun abandoningAfterVerifiedCodeSignsOutLocally() = runTest {
        gateway.updatePasswordError = IllegalStateException("same_password")
        val model = PasswordResetModel("ana@correo.com", backgroundScope, gateway)
        model.sendCode()
        model.codeChanged("123456")
        model.newPassword = "nueva1234"
        model.confirmPassword = "nueva1234"
        model.changePassword()
        assertEquals("La nueva contraseña debe ser distinta a la anterior.", model.errorMessage)
        assertTrue(model.codeVerified)
        model.abandonIfIncomplete()
        assertTrue("signOutLocal" in gateway.calls)
    }

    @Test fun invalidEmailNeverCallsServer() = runTest {
        val model = PasswordResetModel("ana", backgroundScope, gateway)
        assertFalse(model.canSendFirstCode)
        model.sendCode()
        assertEquals("Escribe un correo válido.", model.errorMessage)
        assertTrue(gateway.calls.isEmpty())
    }
}
