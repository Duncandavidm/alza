package app.monavi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Logica pura del cambio de contraseña con codigo y de la politica de contraseña. */
class PasswordResetTests {
    @Test
    fun testPasswordPolicy() {
        assertTrue(PasswordPolicy.isValid("abcdefg1"))
        assertFalse(PasswordPolicy.isValid("abc1"))
        assertFalse(PasswordPolicy.isValid("abcdefgh"))
        assertFalse(PasswordPolicy.isValid("12345678"))
        assertEquals("La contraseña debe tener al menos 8 caracteres.", PasswordPolicy.failureReason("abc1"))
    }

    @Test
    fun testNewPasswordError() {
        assertNull(PasswordResetLogic.newPasswordError(password = "nueva1234", confirmation = "nueva1234"))
        assertEquals(
            "La contraseña debe tener al menos 8 caracteres.",
            PasswordResetLogic.newPasswordError(password = "corta1", confirmation = "corta1"),
        )
        assertEquals(
            "Las contraseñas no coinciden.",
            PasswordResetLogic.newPasswordError(password = "nueva1234", confirmation = "nueva12345"),
        )
        assertEquals(
            "La contraseña debe incluir al menos un numero.",
            PasswordResetLogic.newPasswordError(password = "sololetras", confirmation = "sololetras"),
        )
    }

    @Test
    fun testCanSubmit() {
        assertTrue(PasswordResetLogic.canSubmit(code = "123456", codeAlreadyVerified = false, password = "nueva1234", confirmation = "nueva1234"))
        assertFalse(PasswordResetLogic.canSubmit(code = "12345", codeAlreadyVerified = false, password = "nueva1234", confirmation = "nueva1234"))
        // Codigo ya verificado (reintento tras un rechazo del servidor).
        assertTrue(PasswordResetLogic.canSubmit(code = "", codeAlreadyVerified = true, password = "nueva1234", confirmation = "nueva1234"))
        assertFalse(PasswordResetLogic.canSubmit(code = "123456", codeAlreadyVerified = false, password = "nueva1234", confirmation = "otra1234"))
    }

    @Test
    fun testEmailValidation() {
        assertTrue(PasswordResetLogic.isPlausibleEmail("ana@correo.com"))
        assertTrue(PasswordResetLogic.isPlausibleEmail("  ana@correo.com \n"))
        assertFalse(PasswordResetLogic.isPlausibleEmail(""))
        assertFalse(PasswordResetLogic.isPlausibleEmail("ana"))
        assertFalse(PasswordResetLogic.isPlausibleEmail("@correo.com"))
        assertFalse(PasswordResetLogic.isPlausibleEmail("ana@"))
        assertFalse(PasswordResetLogic.isPlausibleEmail("ana maria@correo.com"))
        assertEquals("ana@correo.com", PasswordResetLogic.trimmedEmail(" ana@correo.com "))
    }

    @Test
    fun testCodeSentMessageNeverConfirmsAccount() {
        assertEquals(
            "Si el correo está registrado, te enviamos un código de 6 dígitos a ana@correo.com.",
            PasswordResetLogic.codeSentMessage(email = "ana@correo.com"),
        )
    }

    @Test
    fun testUpdateErrorMessages() {
        assertEquals(
            "La nueva contraseña debe ser distinta a la anterior.",
            PasswordResetLogic.updateErrorMessage(forErrorText = "New password should be different from the old password. same_password"),
        )
        assertEquals(
            "La contraseña es muy débil. Usa al menos 8 caracteres, con letras y números.",
            PasswordResetLogic.updateErrorMessage(forErrorText = "Password should be at least 8 characters. weak_password"),
        )
        assertEquals(
            "Tu cuenta tiene verificación en 2 pasos. Escribe el código de tu app de autenticación.",
            PasswordResetLogic.updateErrorMessage(forErrorText = "AAL2 session is required insufficient_aal"),
        )
        assertEquals(
            "No hay conexión. Revisa tu internet e inténtalo de nuevo.",
            PasswordResetLogic.updateErrorMessage(forErrorText = "Error Domain=NSURLErrorDomain Code=-1009"),
        )
        assertEquals(
            "No se pudo cambiar la contraseña. Inténtalo de nuevo.",
            PasswordResetLogic.updateErrorMessage(forErrorText = "something else"),
        )
    }
}
