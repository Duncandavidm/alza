package app.monavi.features.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.monavi.core.PasswordPolicy
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.tr
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class EmailAuthMode { SignIn, SignUp }

/**
 * Port de Features/Auth/AuthViewModel.swift (sin Sign in with Apple, que no
 * existe en Android). Inicio de sesión y registro con correo y contraseña,
 * con la pantalla de carga de marca encima mientras se entra.
 */
class AuthViewModel(
    private val gateway: AuthGateway = SupabaseAuthGateway,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000 },
) : ViewModel() {
    var errorMessage by mutableStateOf<String?>(null)
    var infoMessage by mutableStateOf<String?>(null)
    var isSigningIn by mutableStateOf(false)
        private set

    /**
     * BrandLoadingView a pantalla completa encima del formulario mientras se
     * inicia sesión. Al entrar, AppRoot reemplaza esta pantalla por su propia
     * carga; si falla, se quita y se ve el error de siempre.
     */
    var showsSignInOverlay by mutableStateOf(false)
        private set
    var signInOverlayMessage by mutableStateOf(tr("Bienvenido"))
        private set

    var emailAuthMode by mutableStateOf(EmailAuthMode.SignIn)
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var confirmPassword by mutableStateOf("")

    private var overlayStartedAt: Long? = null
    private var fallbackJob: Job? = null

    val isEmailFormValid: Boolean
        get() {
            if (!email.trim().contains("@")) return false
            if (emailAuthMode == EmailAuthMode.SignUp) {
                return PasswordPolicy.isValid(password) && password == confirmPassword
            }
            // Al iniciar sesión no se exige la política actual a una contraseña
            // vieja: solo que no esté vacía.
            return password.isNotEmpty()
        }

    /** "¿No tienes cuenta? Créala" / "¿Ya tienes cuenta? Inicia sesión". */
    fun toggleMode() {
        emailAuthMode = if (emailAuthMode == EmailAuthMode.SignIn) EmailAuthMode.SignUp else EmailAuthMode.SignIn
        errorMessage = null
        infoMessage = null
    }

    fun clearMessages() {
        errorMessage = null
        infoMessage = null
    }

    fun submitEmailForm() {
        viewModelScope.launch { submit() }
    }

    suspend fun submit() {
        errorMessage = null
        infoMessage = null

        val trimmedEmail = email.trim()
        if (!isEmailFormValid) {
            errorMessage = when {
                emailAuthMode == EmailAuthMode.SignUp && !PasswordPolicy.isValid(password) ->
                    PasswordPolicy.failureReason(password)
                emailAuthMode == EmailAuthMode.SignUp && password != confirmPassword -> tr("Las contraseñas no coinciden.")
                else -> tr("Escribe un correo valido.")
            }
            return
        }

        isSigningIn = true
        showSignInOverlay(if (emailAuthMode == EmailAuthMode.SignIn) tr("Bienvenido") else tr("Creando tu cuenta…"))
        try {
            when (emailAuthMode) {
                EmailAuthMode.SignIn -> {
                    gateway.signIn(trimmedEmail, password)
                    scheduleOverlayFallbackDismiss()
                }
                EmailAuthMode.SignUp -> {
                    // Sin confirmación de correo: signUp ya trae la sesión y AppRoot
                    // reacciona. El idioma viaja en los datos del usuario.
                    val hasSession = gateway.signUp(trimmedEmail, password, language = AppLanguage.current.code)
                    if (!hasSession) {
                        // Respaldo por si "Confirm email" sigue encendido.
                        hideSignInOverlay()
                        infoMessage = tr("Te mandamos un correo a %@ para confirmar tu cuenta. Confirma y vuelve a iniciar sesión.", trimmedEmail)
                        emailAuthMode = EmailAuthMode.SignIn
                        password = ""
                        confirmPassword = ""
                    } else {
                        scheduleOverlayFallbackDismiss()
                    }
                }
            }
        } catch (error: Throwable) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            hideSignInOverlay()
            val detail = authErrorText(error).lowercase()
            errorMessage = if ("weak" in detail || "pwned" in detail || "leaked" in detail || "easy to guess" in detail) {
                tr("Esa contraseña es muy común o apareció en filtraciones de otros sitios. Elige otra (por ejemplo, una frase con números).")
            } else if (emailAuthMode == EmailAuthMode.SignIn) {
                tr("No se pudo iniciar sesión: %@", userMessage(error))
            } else {
                tr("No se pudo crear la cuenta: %@", userMessage(error))
            }
        } finally {
            isSigningIn = false
        }
    }

    private fun showSignInOverlay(message: String) {
        signInOverlayMessage = message
        overlayStartedAt = clockMs()
        showsSignInOverlay = true
    }

    /** Quita el overlay respetando el tiempo mínimo en pantalla (0.8 s). */
    private suspend fun hideSignInOverlay() {
        if (!showsSignInOverlay) return
        overlayStartedAt?.let { started ->
            val remaining = MINIMUM_OVERLAY_MS - (clockMs() - started)
            if (remaining > 0) delay(remaining)
        }
        showsSignInOverlay = false
        overlayStartedAt = null
    }

    /** Si la sesión no llega a AppRoot, no dejar a la persona atorada: quitar el overlay a los 6 s. */
    private fun scheduleOverlayFallbackDismiss() {
        fallbackJob?.cancel()
        fallbackJob = viewModelScope.launch {
            delay(6_000)
            showsSignInOverlay = false
            overlayStartedAt = null
        }
    }

    companion object {
        const val MINIMUM_OVERLAY_MS = 800L
    }
}
