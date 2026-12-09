package app.monavi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Logica pura de la verificacion del correo con codigo de 6 digitos. */
class EmailVerificationTests {
    @Test
    fun testSanitizedCodeKeepsOnlySixDigits() {
        assertEquals("", EmailVerificationLogic.sanitizedCode(""))
        assertEquals("123", EmailVerificationLogic.sanitizedCode("123"))
        assertEquals("123456", EmailVerificationLogic.sanitizedCode("123 456"))
        assertEquals("123456", EmailVerificationLogic.sanitizedCode("12-34-56"))
        assertEquals("123456", EmailVerificationLogic.sanitizedCode("1234567890"))
        assertEquals("12", EmailVerificationLogic.sanitizedCode("ab1c2"))
        // Digitos no ASCII (p. ej. arabigos) no cuentan.
        assertEquals("", EmailVerificationLogic.sanitizedCode("١٢٣"))
    }

    @Test
    fun testIsComplete() {
        assertTrue(EmailVerificationLogic.isComplete("012345"))
        assertFalse(EmailVerificationLogic.isComplete("12345"))
        assertFalse(EmailVerificationLogic.isComplete("1234567"))
        assertFalse(EmailVerificationLogic.isComplete("12345a"))
    }

    @Test
    fun testResendTitleAndCooldownClock() {
        assertEquals("Reenviar código", EmailVerificationLogic.resendTitle(remainingSeconds = 0))
        assertEquals("Reenviar código", EmailVerificationLogic.resendTitle(remainingSeconds = -3))
        assertEquals("Reenviar código en 1:00", EmailVerificationLogic.resendTitle(remainingSeconds = 60))
        assertEquals("Reenviar código en 0:45", EmailVerificationLogic.resendTitle(remainingSeconds = 45))
        assertEquals("0:05", EmailVerificationLogic.cooldownClock(5))
        assertEquals(60, EmailVerificationLogic.RESEND_COOLDOWN_SECONDS)
    }

    @Test
    fun testExplanationIncludesEmail() {
        assertEquals(
            "Para canjear premios, confirma tu correo. Te enviamos un código de 6 dígitos a ana@correo.com.",
            EmailVerificationLogic.explanation(email = "ana@correo.com"),
        )
        assertFalse(EmailVerificationLogic.explanation(email = null).contains(" a ."))
    }

    @Test
    fun testIsVerificationRequired() {
        assertTrue(EmailVerificationLogic.isVerificationRequired(message = "Verifica tu correo para canjear"))
        assertTrue(EmailVerificationLogic.isVerificationRequired(message = "ERROR: verifica tu correo para canjear."))
        assertFalse(EmailVerificationLogic.isVerificationRequired(message = "No tienes puntos suficientes"))
    }

    @Test
    fun testVerifyErrorMessages() {
        assertEquals(
            "El código es incorrecto o ya venció. Revísalo o pide uno nuevo.",
            EmailVerificationLogic.verifyErrorMessage(forErrorText = "Token has expired or is invalid otp_expired"),
        )
        assertEquals(
            "Demasiados intentos. Espera unos minutos y vuelve a intentarlo.",
            EmailVerificationLogic.verifyErrorMessage(forErrorText = "Request rate limit reached over_request_rate_limit"),
        )
        assertEquals(
            "No hay conexión. Revisa tu internet e inténtalo de nuevo.",
            EmailVerificationLogic.verifyErrorMessage(forErrorText = "Error Domain=NSURLErrorDomain Code=-1009"),
        )
        assertEquals(
            "No se pudo verificar el código. Inténtalo de nuevo.",
            EmailVerificationLogic.verifyErrorMessage(forErrorText = "algo raro"),
        )
    }

    @Test
    fun testSendErrorMessages() {
        assertEquals(
            "Ya te enviamos un código hace poco. Espera un momento antes de pedir otro.",
            EmailVerificationLogic.sendErrorMessage(forErrorText = "For security purposes, you can only request this after 42 seconds."),
        )
        assertEquals(
            "No se pudo enviar el código. Inténtalo de nuevo en un momento.",
            EmailVerificationLogic.sendErrorMessage(forErrorText = "boom"),
        )
    }

    @Test
    fun testParseBool() {
        assertEquals(true, EmailVerificationLogic.parseBool("true".toByteArray()))
        assertEquals(false, EmailVerificationLogic.parseBool(" false\n".toByteArray()))
        assertEquals(true, EmailVerificationLogic.parseBool("\"true\"".toByteArray()))
        assertNull(EmailVerificationLogic.parseBool("null".toByteArray()))
    }
}
