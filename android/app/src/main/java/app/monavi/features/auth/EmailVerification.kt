package app.monavi.features.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.monavi.core.EmailVerificationLogic
import app.monavi.core.i18n.tr
import app.monavi.data.repo.EmailNotMarkedException
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** EmailVerificationViewModel (EmailVerificationSheet.swift). */
class EmailVerificationModel(
    private val scope: CoroutineScope,
    private val gateway: AuthGateway = SupabaseAuthGateway,
) {
    var email by mutableStateOf<String?>(null)
        private set
    var code by mutableStateOf("")
        private set
    var isSending by mutableStateOf(false)
        private set
    var isVerifying by mutableStateOf(false)
        private set
    var cooldownRemaining by mutableIntStateOf(0)
        private set
    var didSendCode by mutableStateOf(false)
        private set
    var didVerify by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    private var hasStarted = false
    private var cooldownJob: Job? = null

    val explanation: String get() = EmailVerificationLogic.explanation(email)
    val resendTitle: String get() = EmailVerificationLogic.resendTitle(cooldownRemaining)
    val canResend: Boolean get() = email != null && cooldownRemaining == 0 && !isSending && !isVerifying

    /** Al aparecer: lee el correo de la sesión y manda el primer código. */
    suspend fun start() {
        if (hasStarted) return
        hasStarted = true
        email = gateway.currentEmail()
        if (email == null) {
            errorMessage = tr("No encontramos un correo en tu cuenta. Cierra sesión y vuelve a entrar.")
            return
        }
        sendCode()
    }

    suspend fun sendCode() {
        val target = email ?: return
        if (isSending || cooldownRemaining != 0) return
        isSending = true
        errorMessage = null
        try {
            gateway.sendEmailCode(target)
            didSendCode = true
            startCooldown()
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            val message = EmailVerificationLogic.sendErrorMessage(authErrorText(error))
            errorMessage = message
            // Si Supabase dijo "espera", igual arrancar la espera para no insistir.
            if (message == tr("Ya te enviamos un código hace poco. Espera un momento antes de pedir otro.")) startCooldown()
        } finally {
            isSending = false
        }
    }

    /** Cada cambio del campo: deja solo 6 dígitos y verifica al completarlos. */
    fun codeChanged(newValue: String) {
        val sanitized = EmailVerificationLogic.sanitizedCode(newValue)
        val changed = sanitized != code
        code = sanitized
        if (sanitized.isNotEmpty()) errorMessage = null
        if (changed && EmailVerificationLogic.isComplete(sanitized)) {
            scope.launch { verify(sanitized) }
        }
    }

    internal suspend fun verify(submitted: String) {
        val target = email ?: return
        if (isVerifying || didVerify) return
        isVerifying = true
        try {
            gateway.verifyEmailCode(target, submitted)
            didVerify = true
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            errorMessage = if (error is EmailNotMarkedException) {
                tr("Tu código se aceptó, pero no pudimos guardar la verificación. Pide un código nuevo e inténtalo otra vez.")
            } else {
                EmailVerificationLogic.verifyErrorMessage(authErrorText(error))
            }
            code = ""
        } finally {
            isVerifying = false
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownRemaining = EmailVerificationLogic.RESEND_COOLDOWN_SECONDS
        cooldownJob = scope.launch {
            while (true) {
                delay(1_000)
                if (cooldownRemaining <= 1) {
                    cooldownRemaining = 0
                    return@launch
                }
                cooldownRemaining -= 1
            }
        }
    }

    fun stop() {
        cooldownJob?.cancel()
        cooldownJob = null
    }

    /** Solo para las capturas. */
    internal fun previewState(email: String?, cooldown: Int, sending: Boolean = false, error: String? = null) {
        hasStarted = true
        this.email = email
        cooldownRemaining = cooldown
        isSending = sending
        errorMessage = error
    }
}

/**
 * Verificación del correo con un código de 6 dígitos (EmailVerificationSheet.swift).
 * Lo usan Premios (antes del primer canje) y "Mi perfil"; está aquí para que
 * esas pantallas la presenten igual que en iOS.
 *
 * @param onVerified se llama después de verificar, justo antes de cerrar.
 */
@Composable
fun EmailVerificationSheet(onDismiss: () -> Unit, onVerified: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val model = remember { EmailVerificationModel(scope) }
    val verified by rememberUpdatedState(onVerified)
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(model) { model.start() }
    LaunchedEffect(model.didVerify) {
        if (model.didVerify) {
            model.stop()
            verified()
            dismiss()
        }
    }
    DisposableEffect(model) { onDispose { model.stop() } }
    IosSheet(onDismissRequest = onDismiss, dismissEnabled = !model.isVerifying) {
        EmailVerificationContent(model, onCancel = onDismiss)
    }
}

@Composable
internal fun EmailVerificationContent(model: EmailVerificationModel, onCancel: () -> Unit) {
    val scope = rememberCoroutineScope()
    val type = MonAviTheme.type
    IosSheetScaffold(title = tr("Verificar correo"), onCancel = onCancel) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Icon(Icons.Filled.MarkEmailUnread, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(48.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Confirma tu correo"), style = type.title2.rounded().bold(), color = MonAviTheme.colors.label)
                Text(model.explanation, style = type.subheadline.rounded(), color = MonAviTheme.colors.secondaryLabel)
            }
            SixDigitCodeField(
                value = model.code,
                onValueChange = model::codeChanged,
                accessibilityLabel = tr("Código de 6 dígitos"),
                enabled = !model.isVerifying,
            )
            when {
                model.isVerifying -> ProgressRow(tr("Verificando…"))
                model.isSending -> ProgressRow(tr("Enviando código…"))
            }
            AlertText(model.errorMessage)
            TintTextButton(
                model.resendTitle,
                onClick = { scope.launch { model.sendCode() } },
                enabled = model.canResend,
                style = type.subheadline.rounded().weight(FontWeight.SemiBold).monospacedDigit(),
            )
            Text(
                tr("Puede tardar unos minutos en llegar. Revisa también la carpeta de spam o promociones."),
                style = type.caption,
                color = MonAviTheme.colors.secondaryLabel,
            )
        }
    }
}
