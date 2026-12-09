package app.monavi.features.auth

import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import java.io.IOException

// Lógica pura de Features/Auth (EmailVerification.swift, PasswordReset.swift) y
// Core/PasswordPolicy.swift. Sin red: se prueba en AuthLogicTest.

/**
 * Regla de contraseña del lado del cliente (Core/PasswordPolicy.swift).
 * TODO(core): reemplazar por core.PasswordPolicy
 */
internal object PasswordPolicyLocal {
    const val MINIMUM_LENGTH = 8

    private fun length(password: String) = password.codePointCount(0, password.length)

    private fun hasLetter(password: String) = password.any { it.isLetter() }

    /** `Character.isNumber` de Swift: dígitos y otros números (½, Ⅷ...). */
    private fun hasNumber(password: String) = password.any {
        when (Character.getType(it).toByte()) {
            Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER -> true
            else -> false
        }
    }

    fun isValid(password: String): Boolean =
        length(password) >= MINIMUM_LENGTH && hasLetter(password) && hasNumber(password)

    val requirementsText: String = "Al menos $MINIMUM_LENGTH caracteres, con letras y numeros."

    fun failureReason(password: String): String = when {
        length(password) < MINIMUM_LENGTH -> "La contraseña debe tener al menos $MINIMUM_LENGTH caracteres."
        !hasLetter(password) -> "La contraseña debe incluir al menos una letra."
        !hasNumber(password) -> "La contraseña debe incluir al menos un numero."
        else -> "La contraseña no es valida."
    }
}

/** EmailVerification.swift `EmailVerificationLogic`: código de 6 dígitos, espera y errores. */
object EmailVerificationLogic {
    const val CODE_LENGTH = 6
    const val RESEND_COOLDOWN_SECONDS = 60

    /** Deja solo dígitos ASCII (también los que se pegan con espacios o guiones) y como máximo 6. */
    fun sanitizedCode(text: String): String = text.filter { it in '0'..'9' }.take(CODE_LENGTH)

    fun isComplete(code: String): Boolean = code.length == CODE_LENGTH && code.all { it in '0'..'9' }

    fun resendTitle(remainingSeconds: Int): String =
        if (remainingSeconds <= 0) "Reenviar código" else "Reenviar código en ${cooldownClock(remainingSeconds)}"

    /** 60 -> "1:00", 45 -> "0:45", 5 -> "0:05". */
    fun cooldownClock(seconds: Int): String {
        val clamped = maxOf(0, seconds)
        return "%d:%02d".format(clamped / 60, clamped % 60)
    }

    fun explanation(email: String?): String =
        if (email.isNullOrEmpty()) {
            "Para canjear premios, confirma tu correo. Te enviamos un código de 6 dígitos."
        } else {
            "Para canjear premios, confirma tu correo. Te enviamos un código de 6 dígitos a $email."
        }

    fun verifyErrorMessage(errorText: String): String {
        val lower = errorText.lowercase()
        return when {
            isRateLimit(lower) -> "Demasiados intentos. Espera unos minutos y vuelve a intentarlo."
            isNetwork(lower) -> "No hay conexión. Revisa tu internet e inténtalo de nuevo."
            "expired" in lower || "otp_expired" in lower -> "El código es incorrecto o ya venció. Revísalo o pide uno nuevo."
            "invalid" in lower || "token" in lower || "otp" in lower -> "El código no es correcto. Revísalo o pide uno nuevo."
            else -> "No se pudo verificar el código. Inténtalo de nuevo."
        }
    }

    fun sendErrorMessage(errorText: String): String {
        val lower = errorText.lowercase()
        return when {
            isRateLimit(lower) -> "Ya te enviamos un código hace poco. Espera un momento antes de pedir otro."
            isNetwork(lower) -> "No hay conexión. Revisa tu internet e inténtalo de nuevo."
            else -> "No se pudo enviar el código. Inténtalo de nuevo en un momento."
        }
    }

    internal fun isRateLimit(lower: String): Boolean =
        "rate limit" in lower || "rate_limit" in lower || "too many" in lower || "429" in lower ||
            "security purposes" in lower

    internal fun isNetwork(lower: String): Boolean =
        "nsurlerrordomain" in lower || "offline" in lower || "network connection" in lower || "internet" in lower

    /**
     * Texto para clasificar un error: el mensaje más el código de Auth (como
     * `localizedDescription + String(describing:)` en iOS). Los errores de red de
     * Android se marcan con las mismas palabras que reconoce iOS ("offline").
     */
    fun errorText(error: Throwable): String {
        val parts = mutableListOf(userMessage(error))
        if (error is RestException) parts += error.error
        if (error is AuthRestException) parts += error.errorCode?.value.orEmpty()
        parts += error.javaClass.simpleName
        if (isNetworkError(error)) parts += "offline network connection"
        return parts.joinToString(" ")
    }
}

/** Texto del error para la persona (el `localizedDescription` de iOS). */
internal fun userMessage(error: Throwable): String = when {
    isNetworkError(error) -> "Parece que no hay conexión a Internet."
    error is RestException -> error.description ?: error.error
    else -> error.message ?: error.toString()
}

internal fun isNetworkError(error: Throwable): Boolean {
    var current: Throwable? = error
    while (current != null) {
        if (current is HttpRequestException || current is IOException) return true
        current = current.cause
    }
    return false
}

/** PasswordReset.swift `PasswordResetLogic`. */
object PasswordResetLogic {
    fun trimmedEmail(email: String): String = email.trim()

    /** Validación mínima del correo antes de pedir el código. */
    fun isPlausibleEmail(email: String): Boolean {
        val trimmed = trimmedEmail(email)
        val at = trimmed.indexOf('@')
        if (at < 0) return false
        val local = trimmed.substring(0, at)
        val domain = trimmed.substring(at + 1)
        return local.isNotEmpty() && domain.isNotEmpty() && !trimmed.contains(' ')
    }

    /** Texto del paso 2. Nunca confirma si el correo existe. */
    fun codeSentMessage(email: String): String =
        "Si el correo está registrado, te enviamos un código de 6 dígitos a $email."

    const val MISMATCH_MESSAGE = "Las contraseñas no coinciden."

    fun newPasswordError(password: String, confirmation: String): String? = when {
        !PasswordPolicyLocal.isValid(password) -> PasswordPolicyLocal.failureReason(password)
        password != confirmation -> MISMATCH_MESSAGE
        else -> null
    }

    fun canSubmit(code: String, codeAlreadyVerified: Boolean, password: String, confirmation: String): Boolean =
        (codeAlreadyVerified || EmailVerificationLogic.isComplete(code)) &&
            newPasswordError(password, confirmation) == null

    fun updateErrorMessage(errorText: String): String {
        val lower = errorText.lowercase()
        return when {
            "same_password" in lower || "different from the old" in lower ->
                "La nueva contraseña debe ser distinta a la anterior."
            "weak_password" in lower || "password should" in lower || "weak password" in lower ->
                "La contraseña es muy débil. Usa al menos ${PasswordPolicyLocal.MINIMUM_LENGTH} caracteres, con letras y números."
            "insufficient_aal" in lower || "aal2" in lower ->
                "Tu cuenta tiene verificación en 2 pasos. Escribe el código de tu app de autenticación."
            "rate limit" in lower || "rate_limit" in lower || "too many" in lower ->
                "Demasiados intentos. Espera unos minutos y vuelve a intentarlo."
            "nsurlerrordomain" in lower || "offline" in lower || "network connection" in lower || "internet" in lower ->
                "No hay conexión. Revisa tu internet e inténtalo de nuevo."
            else -> "No se pudo cambiar la contraseña. Inténtalo de nuevo."
        }
    }
}
