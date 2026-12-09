package app.monavi.core

import java.util.Locale

// Port de MonAvi/Core/PasswordPolicy.swift, Features/Auth/PasswordReset.swift,
// Features/Auth/EmailVerification.swift (parte pura) y el formateador de
// Core/PushTokenService.swift.

/** Regla de contraseña del lado del cliente (el servidor tiene la suya). */
object PasswordPolicy {
    const val MINIMUM_LENGTH = 8

    /** Largo + al menos una letra y un numero. */
    fun isValid(password: String): Boolean {
        if (password.swiftCount() < MINIMUM_LENGTH) return false
        return password.any { it.isSwiftLetter() } && password.any { it.isSwiftNumber() }
    }

    val requirementsText: String get() = L("Al menos %@ caracteres, con letras y numeros.", "$MINIMUM_LENGTH")

    fun failureReason(password: String): String {
        if (password.swiftCount() < MINIMUM_LENGTH) return L("La contraseña debe tener al menos %@ caracteres.", "$MINIMUM_LENGTH")
        if (!password.any { it.isSwiftLetter() }) return L("La contraseña debe incluir al menos una letra.")
        if (!password.any { it.isSwiftNumber() }) return L("La contraseña debe incluir al menos un numero.")
        return L("La contraseña no es valida.")
    }
}

/** Cambio de contraseña con codigo de 6 digitos (PasswordResetSheet). */
object PasswordResetLogic {
    fun trimmedEmail(email: String): String = email.trimSwift()

    fun isPlausibleEmail(email: String): Boolean {
        val trimmed = trimmedEmail(email)
        val at = trimmed.indexOf('@')
        if (at < 0) return false
        val local = trimmed.substring(0, at)
        val domain = trimmed.substring(at + 1)
        return local.isNotEmpty() && domain.isNotEmpty() && !trimmed.contains(" ")
    }

    /** Nunca confirma si el correo existe. */
    fun codeSentMessage(email: String): String =
        L("Si el correo está registrado, te enviamos un código de 6 dígitos a %@.", email)

    val mismatchMessage: String get() = L("Las contraseñas no coinciden.")

    fun newPasswordError(password: String, confirmation: String): String? {
        if (!PasswordPolicy.isValid(password)) return PasswordPolicy.failureReason(password)
        if (password != confirmation) return mismatchMessage
        return null
    }

    fun canSubmit(code: String, codeAlreadyVerified: Boolean, password: String, confirmation: String): Boolean =
        (codeAlreadyVerified || EmailVerificationLogic.isComplete(code)) && newPasswordError(password, confirmation) == null

    fun updateErrorMessage(forErrorText: String): String {
        val lower = forErrorText.lowercase(Locale.ROOT)
        if (lower.contains("same_password") || lower.contains("different from the old")) {
            return L("La nueva contraseña debe ser distinta a la anterior.")
        }
        if (lower.contains("weak_password") || lower.contains("password should") || lower.contains("weak password")) {
            return L("La contraseña es muy débil. Usa al menos %@ caracteres, con letras y números.", "${PasswordPolicy.MINIMUM_LENGTH}")
        }
        if (lower.contains("insufficient_aal") || lower.contains("aal2")) {
            return L("Tu cuenta tiene verificación en 2 pasos. Escribe el código de tu app de autenticación.")
        }
        if (lower.contains("rate limit") || lower.contains("rate_limit") || lower.contains("too many")) {
            return L("Demasiados intentos. Espera unos minutos y vuelve a intentarlo.")
        }
        if (lower.contains("nsurlerrordomain") || lower.contains("offline") || lower.contains("network connection") || lower.contains("internet")) {
            return L("No hay conexión. Revisa tu internet e inténtalo de nuevo.")
        }
        return L("No se pudo cambiar la contraseña. Inténtalo de nuevo.")
    }
}

/** Verificacion del correo con codigo de 6 digitos (antes del primer canje). */
object EmailVerificationLogic {
    const val CODE_LENGTH = 6
    const val RESEND_COOLDOWN_SECONDS = 60

    /** Texto con el que `redeem_reward` / `use_benefit` rechazan sin correo verificado. */
    const val VERIFICATION_REQUIRED_MESSAGE = "Verifica tu correo para"

    /** Solo digitos ASCII, como maximo 6. */
    fun sanitizedCode(text: String): String = text.filter { it.isAsciiDigit() }.take(CODE_LENGTH)

    fun isComplete(code: String): Boolean = code.length == CODE_LENGTH && code.all { it.isAsciiDigit() }

    fun resendTitle(remainingSeconds: Int): String {
        if (remainingSeconds <= 0) return L("Reenviar código")
        return L("Reenviar código en %@", cooldownClock(remainingSeconds))
    }

    /** 60 -> "1:00", 45 -> "0:45", 5 -> "0:05". */
    fun cooldownClock(seconds: Int): String {
        val clamped = maxOf(0, seconds)
        return String.format(Locale.US, "%d:%02d", clamped / 60, clamped % 60)
    }

    fun explanation(email: String?): String {
        if (email.isNullOrEmpty()) return L("Para canjear premios, confirma tu correo. Te enviamos un código de 6 dígitos.")
        return L("Para canjear premios, confirma tu correo. Te enviamos un código de 6 dígitos a %@.", email)
    }

    /** true si el error del canje es el de "falta verificar el correo" (sin mayusculas ni tildes). */
    fun isVerificationRequired(message: String): Boolean =
        message.foldedLowercase().contains(VERIFICATION_REQUIRED_MESSAGE.foldedLowercase())

    fun verifyErrorMessage(forErrorText: String): String {
        val lower = forErrorText.lowercase(Locale.ROOT)
        if (isRateLimit(lower)) return L("Demasiados intentos. Espera unos minutos y vuelve a intentarlo.")
        if (isNetwork(lower)) return L("No hay conexión. Revisa tu internet e inténtalo de nuevo.")
        if (lower.contains("expired") || lower.contains("otp_expired")) return L("El código es incorrecto o ya venció. Revísalo o pide uno nuevo.")
        if (lower.contains("invalid") || lower.contains("token") || lower.contains("otp")) return L("El código no es correcto. Revísalo o pide uno nuevo.")
        return L("No se pudo verificar el código. Inténtalo de nuevo.")
    }

    fun sendErrorMessage(forErrorText: String): String {
        val lower = forErrorText.lowercase(Locale.ROOT)
        if (isRateLimit(lower)) return L("Ya te enviamos un código hace poco. Espera un momento antes de pedir otro.")
        if (isNetwork(lower)) return L("No hay conexión. Revisa tu internet e inténtalo de nuevo.")
        return L("No se pudo enviar el código. Inténtalo de nuevo en un momento.")
    }

    private fun isRateLimit(lower: String): Boolean =
        lower.contains("rate limit") || lower.contains("rate_limit") || lower.contains("too many") ||
            lower.contains("429") || lower.contains("security purposes")

    private fun isNetwork(lower: String): Boolean =
        lower.contains("nsurlerrordomain") || lower.contains("offline") ||
            lower.contains("network connection") || lower.contains("internet")

    /** Booleano de una RPC escalar (`true`/`false`, a veces entre comillas o con espacios). */
    fun parseBool(data: ByteArray): Boolean? = parseBool(String(data, Charsets.UTF_8))

    fun parseBool(raw: String): Boolean? {
        val text = raw.trimSwift().trim('"').lowercase(Locale.ROOT)
        return when (text) {
            "true", "t" -> true
            "false", "f" -> false
            else -> null
        }
    }

    /** Texto para clasificar un error: mensaje + descripcion completa. */
    fun errorText(error: Throwable): String = "${error.message ?: ""} $error"
}

/** Token de push (APNs/FCM en bytes) -> hex en minusculas. */
object PushTokenFormatter {
    fun hexString(data: ByteArray): String = data.joinToString("") { String.format(Locale.US, "%02x", it.toInt() and 0xFF) }
}
