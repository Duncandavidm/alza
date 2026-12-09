package app.monavi.features.auth

import app.monavi.core.EmailVerificationLogic
import app.monavi.core.PasswordPolicy
import app.monavi.core.PasswordResetLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Port de MonAviTests/PasswordResetTests.swift y EmailVerificationTests.swift. */
class AuthLogicTest {
    @Test fun passwordPolicy() {
        assertTrue(PasswordPolicy.isValid("abcdefg1"))
        assertFalse(PasswordPolicy.isValid("abc1"))
        assertFalse(PasswordPolicy.isValid("abcdefgh"))
        assertFalse(PasswordPolicy.isValid("12345678"))
        assertEquals("La contraseña debe tener al menos 8 caracteres.", PasswordPolicy.failureReason("abc1"))
    }

    @Test fun newPasswordError() {
        assertNull(PasswordResetLogic.newPasswordError("nueva1234", "nueva1234"))
        assertEquals("La contraseña debe tener al menos 8 caracteres.", PasswordResetLogic.newPasswordError("corta1", "corta1"))
        assertEquals("Las contraseñas no coinciden.", PasswordResetLogic.newPasswordError("nueva1234", "nueva12345"))
        assertEquals("La contraseña debe incluir al menos un numero.", PasswordResetLogic.newPasswordError("sololetras", "sololetras"))
    }

    @Test fun canSubmit() {
        assertTrue(PasswordResetLogic.canSubmit("123456", false, "nueva1234", "nueva1234"))
        assertFalse(PasswordResetLogic.canSubmit("12345", false, "nueva1234", "nueva1234"))
        assertTrue(PasswordResetLogic.canSubmit("", true, "nueva1234", "nueva1234"))
        assertFalse(PasswordResetLogic.canSubmit("123456", false, "nueva1234", "otra1234"))
    }

    @Test fun emailValidation() {
        assertTrue(PasswordResetLogic.isPlausibleEmail("ana@correo.com"))
        assertTrue(PasswordResetLogic.isPlausibleEmail("  ana@correo.com \n"))
        assertFalse(PasswordResetLogic.isPlausibleEmail(""))
        assertFalse(PasswordResetLogic.isPlausibleEmail("ana"))
        assertFalse(PasswordResetLogic.isPlausibleEmail("@correo.com"))
        assertFalse(PasswordResetLogic.isPlausibleEmail("ana@"))
        assertFalse(PasswordResetLogic.isPlausibleEmail("ana maria@correo.com"))
        assertEquals("ana@correo.com", PasswordResetLogic.trimmedEmail(" ana@correo.com "))
    }

    @Test fun codeSentMessageNeverConfirmsAccount() {
        assertEquals(
            "Si el correo está registrado, te enviamos un código de 6 dígitos a ana@correo.com.",
            PasswordResetLogic.codeSentMessage("ana@correo.com"),
        )
    }

    @Test fun updateErrorMessages() {
        assertEquals(
            "La nueva contraseña debe ser distinta a la anterior.",
            PasswordResetLogic.updateErrorMessage("New password should be different from the old password. same_password"),
        )
        assertEquals(
            "La contraseña es muy débil. Usa al menos 8 caracteres, con letras y números.",
            PasswordResetLogic.updateErrorMessage("Password should be at least 8 characters. weak_password"),
        )
        assertEquals(
            "Tu cuenta tiene verificación en 2 pasos. Escribe el código de tu app de autenticación.",
            PasswordResetLogic.updateErrorMessage("AAL2 session is required insufficient_aal"),
        )
        assertEquals("No hay conexión. Revisa tu internet e inténtalo de nuevo.", PasswordResetLogic.updateErrorMessage("offline network connection"))
        assertEquals("No se pudo cambiar la contraseña. Inténtalo de nuevo.", PasswordResetLogic.updateErrorMessage("something else"))
    }

    @Test fun sanitizedCodeKeepsOnlySixAsciiDigits() {
        assertEquals("", EmailVerificationLogic.sanitizedCode(""))
        assertEquals("123456", EmailVerificationLogic.sanitizedCode("123 456"))
        assertEquals("123456", EmailVerificationLogic.sanitizedCode("12-34-56"))
        assertEquals("123456", EmailVerificationLogic.sanitizedCode("1234567890"))
        assertEquals("12", EmailVerificationLogic.sanitizedCode("ab1c2"))
        assertEquals("", EmailVerificationLogic.sanitizedCode("١٢٣"))
    }

    @Test fun isCompleteAndResendTitle() {
        assertTrue(EmailVerificationLogic.isComplete("012345"))
        assertFalse(EmailVerificationLogic.isComplete("12345"))
        assertFalse(EmailVerificationLogic.isComplete("12345a"))
        assertEquals("Reenviar código", EmailVerificationLogic.resendTitle(0))
        assertEquals("Reenviar código", EmailVerificationLogic.resendTitle(-3))
        assertEquals("Reenviar código en 1:00", EmailVerificationLogic.resendTitle(60))
        assertEquals("Reenviar código en 0:45", EmailVerificationLogic.resendTitle(45))
        assertEquals("0:05", EmailVerificationLogic.cooldownClock(5))
    }

    @Test fun explanationIncludesEmail() {
        assertEquals(
            "Para canjear premios, confirma tu correo. Te enviamos un código de 6 dígitos a ana@correo.com.",
            EmailVerificationLogic.explanation("ana@correo.com"),
        )
        assertFalse(EmailVerificationLogic.explanation(null).contains(" a ."))
    }

    @Test fun verifyAndSendErrorMessages() {
        assertEquals("El código es incorrecto o ya venció. Revísalo o pide uno nuevo.", EmailVerificationLogic.verifyErrorMessage("Token has expired or is invalid otp_expired"))
        assertEquals("Demasiados intentos. Espera unos minutos y vuelve a intentarlo.", EmailVerificationLogic.verifyErrorMessage("Request rate limit reached over_request_rate_limit"))
        assertEquals("No se pudo verificar el código. Inténtalo de nuevo.", EmailVerificationLogic.verifyErrorMessage("algo raro"))
        assertEquals(
            "Ya te enviamos un código hace poco. Espera un momento antes de pedir otro.",
            EmailVerificationLogic.sendErrorMessage("For security purposes, you can only request this after 42 seconds."),
        )
        assertEquals("No se pudo enviar el código. Inténtalo de nuevo en un momento.", EmailVerificationLogic.sendErrorMessage("boom"))
    }

    @Test fun networkErrorsAreRecognized() {
        val error = java.io.IOException("Unable to resolve host")
        assertTrue(isNetworkError(error))
        assertEquals("No hay conexión. Revisa tu internet e inténtalo de nuevo.", EmailVerificationLogic.verifyErrorMessage(authErrorText(error)))
    }
}
