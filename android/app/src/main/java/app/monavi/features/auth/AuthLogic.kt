package app.monavi.features.auth

import app.monavi.core.i18n.tr
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import java.io.IOException

// La parte de Android de la lógica de Auth: clasificar los errores de supabase-kt y de red.
// PasswordPolicy, PasswordResetLogic y EmailVerificationLogic vienen de core/AuthLogic.kt.

/**
 * Texto para clasificar un error: el mensaje más el código de Auth (como
 * `localizedDescription + String(describing:)` en iOS). Los errores de red de
 * Android se marcan con las mismas palabras que reconoce iOS ("offline").
 */
internal fun authErrorText(error: Throwable): String {
    val parts = mutableListOf(userMessage(error))
    if (error is RestException) parts += error.error
    if (error is AuthRestException) parts += error.errorCode?.value.orEmpty()
    parts += error.javaClass.simpleName
    if (isNetworkError(error)) parts += "offline network connection"
    return parts.joinToString(" ")
}

/** Texto del error para la persona (el `localizedDescription` de iOS). */
internal fun userMessage(error: Throwable): String = when {
    isNetworkError(error) -> tr("Parece que no hay conexión a Internet.")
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
