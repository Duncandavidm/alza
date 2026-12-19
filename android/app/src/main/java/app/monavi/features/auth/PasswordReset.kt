package app.monavi.features.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.monavi.core.EmailVerificationLogic
import app.monavi.core.PasswordPolicy
import app.monavi.core.PasswordResetLogic
import app.monavi.core.i18n.tr
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ámbito que sobrevive al cierre de una hoja (p. ej. cerrar la sesión a medias). */
internal val detachedAuthScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/**
 * Estado de "¿Olvidaste tu contraseña?" (PasswordResetViewModel de
 * PasswordResetSheet.swift): todo con un código de 6 dígitos. Al terminar el
 * usuario queda con sesión iniciada.
 */
class PasswordResetModel(
    initialEmail: String,
    private val scope: CoroutineScope,
    private val gateway: AuthGateway = SupabaseAuthGateway,
) {
    enum class Step { Email, Reset, TwoFactor, Done }

    var step by mutableStateOf(Step.Email)
        private set
    var email by mutableStateOf(PasswordResetLogic.trimmedEmail(initialEmail))
    var sentToEmail by mutableStateOf("")
        private set
    var code by mutableStateOf("")
        private set
    var newPassword by mutableStateOf("")
    var confirmPassword by mutableStateOf("")
    var twoFactorCode by mutableStateOf("")
        private set
    var isSending by mutableStateOf(false)
        private set
    var isWorking by mutableStateOf(false)
        private set
    var cooldownRemaining by mutableIntStateOf(0)
        private set

    /** true después de verifyOTP: ya hay sesión y el código se consumió. */
    var codeVerified by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    private var cooldownJob: Job? = null

    val codeSentMessage: String get() = PasswordResetLogic.codeSentMessage(sentToEmail)
    val resendTitle: String get() = EmailVerificationLogic.resendTitle(cooldownRemaining)
    val canSendFirstCode: Boolean get() = PasswordResetLogic.isPlausibleEmail(email) && !isSending
    val canResend: Boolean
        get() = step == Step.Reset && !codeVerified && cooldownRemaining == 0 && !isSending && !isWorking
    val canSubmit: Boolean
        get() = !isWorking && PasswordResetLogic.canSubmit(code, codeVerified, newPassword, confirmPassword)

    /** Ayuda en vivo bajo los campos de contraseña: solo cuando ya escribió algo. */
    val passwordHint: String?
        get() = when {
            newPassword.isEmpty() -> null
            !PasswordPolicy.isValid(newPassword) -> PasswordPolicy.failureReason(newPassword)
            confirmPassword.isNotEmpty() && newPassword != confirmPassword -> PasswordResetLogic.mismatchMessage
            else -> null
        }

    // Enviar código

    /** Paso 1 (y "Reenviar código"). Nunca dice si el correo existe. */
    suspend fun sendCode() {
        val target = if (step == Step.Email) PasswordResetLogic.trimmedEmail(email) else sentToEmail
        if (!PasswordResetLogic.isPlausibleEmail(target)) {
            errorMessage = tr("Escribe un correo válido.")
            return
        }
        if (isSending || cooldownRemaining != 0) return
        isSending = true
        errorMessage = null
        try {
            gateway.resetPasswordForEmail(target)
            moveToResetStep(target)
        } catch (error: Throwable) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            val message = EmailVerificationLogic.sendErrorMessage(authErrorText(error))
            // Si Supabase dijo "espera", puede que ya tenga un código de hace
            // un momento: pasar al paso 2 igual y arrancar la espera.
            if (message == tr("Ya te enviamos un código hace poco. Espera un momento antes de pedir otro.")) moveToResetStep(target)
            errorMessage = message
        } finally {
            isSending = false
        }
    }

    private fun moveToResetStep(target: String) {
        sentToEmail = target
        if (step == Step.Email) {
            code = ""
            step = Step.Reset
        }
        startCooldown()
    }

    /** "Cambiar correo": volver al paso 1. */
    fun editEmail() {
        if (isWorking || codeVerified) return
        stopCooldown()
        cooldownRemaining = 0
        code = ""
        errorMessage = null
        email = sentToEmail
        step = Step.Email
    }

    /** Cada cambio del campo del código: solo dígitos, máximo 6. */
    fun codeChanged(newValue: String) {
        val sanitized = EmailVerificationLogic.sanitizedCode(newValue)
        code = sanitized
        if (sanitized.isNotEmpty()) errorMessage = null
    }

    fun twoFactorCodeChanged(newValue: String) {
        val sanitized = EmailVerificationLogic.sanitizedCode(newValue)
        val changed = sanitized != twoFactorCode
        twoFactorCode = sanitized
        if (sanitized.isNotEmpty()) errorMessage = null
        if (changed && EmailVerificationLogic.isComplete(sanitized)) {
            scope.launch { verifyTwoFactor() }
        }
    }

    // Cambiar contraseña

    suspend fun changePassword() {
        if (isWorking) return
        if (!codeVerified && !EmailVerificationLogic.isComplete(code)) {
            errorMessage = tr("Escribe el código de 6 dígitos que te enviamos.")
            return
        }
        PasswordResetLogic.newPasswordError(newPassword, confirmPassword)?.let {
            errorMessage = it
            return
        }
        isWorking = true
        errorMessage = null
        try {
            if (!codeVerified) {
                try {
                    // Verificar el código de recuperación crea la sesión.
                    gateway.verifyRecoveryCode(sentToEmail, code)
                    codeVerified = true
                    stopCooldown()
                } catch (error: Throwable) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    errorMessage = EmailVerificationLogic.verifyErrorMessage(authErrorText(error))
                    code = ""
                    return
                }
            }
            if (gateway.isMfaChallengeRequired()) {
                step = Step.TwoFactor
                return
            }
            savePassword()
        } finally {
            isWorking = false
        }
    }

    internal suspend fun verifyTwoFactor() {
        val submitted = EmailVerificationLogic.sanitizedCode(twoFactorCode)
        if (!codeVerified || isWorking || !EmailVerificationLogic.isComplete(submitted)) return
        isWorking = true
        errorMessage = null
        try {
            try {
                val factorId = gateway.firstVerifiedFactorId()
                if (factorId == null) {
                    errorMessage = tr("No encontramos tu verificación en 2 pasos. Inténtalo de nuevo.")
                    return
                }
                gateway.verifyMfa(factorId, submitted)
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                errorMessage = tr("El código de tu app de autenticación no es correcto. Inténtalo de nuevo.")
                twoFactorCode = ""
                return
            }
            savePassword()
        } finally {
            isWorking = false
        }
    }

    /** Guarda la nueva contraseña con la sesión que dejó verifyOTP. */
    private suspend fun savePassword() {
        try {
            gateway.updatePassword(newPassword)
            errorMessage = null
            step = Step.Done
        } catch (error: Throwable) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            val text = authErrorText(error)
            errorMessage = PasswordResetLogic.updateErrorMessage(text)
            val lower = text.lowercase()
            if ("insufficient_aal" in lower || "aal2" in lower) {
                step = Step.TwoFactor
            } else if (step == Step.TwoFactor) {
                // Contraseña rechazada: volver a los campos para escribir otra.
                step = Step.Reset
            }
        }
    }

    /**
     * Al cerrar la hoja sin terminar: si el código ya se verificó (hay sesión)
     * pero la contraseña no se cambió, cerrar esa sesión (solo este equipo).
     */
    suspend fun abandonIfIncomplete() {
        stopCooldown()
        if (!codeVerified || step == Step.Done) return
        runCatching { gateway.signOutLocal() }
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

    private fun stopCooldown() {
        cooldownJob?.cancel()
        cooldownJob = null
    }

    /** Solo para las capturas: deja el modelo en un paso concreto. */
    internal fun previewState(step: Step, sentTo: String = email, code: String = "", verified: Boolean = false) {
        this.step = step
        sentToEmail = sentTo
        this.code = code
        codeVerified = verified
    }
}

/**
 * Hoja "Recuperar contraseña" (PasswordResetSheet.swift).
 *
 * @param onHoldAuthScreen true al aparecer, false al cerrar: mientras dure,
 *   la raíz sigue mostrando Auth aunque verifyOTP ya haya creado la sesión.
 */
@Composable
fun PasswordResetSheet(
    initialEmail: String,
    onHoldAuthScreen: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val model = remember { PasswordResetModel(initialEmail, scope) }
    val hold by rememberUpdatedState(onHoldAuthScreen)
    DisposableEffect(model) {
        hold(true)
        onDispose {
            detachedAuthScope.launch {
                model.abandonIfIncomplete()
                hold(false)
            }
        }
    }
    LaunchedEffect(model.step) {
        if (model.step == PasswordResetModel.Step.Done) {
            delay(1_600)
            onDismiss()
        }
    }
    IosSheet(
        onDismissRequest = onDismiss,
        dismissEnabled = !model.isWorking && model.step != PasswordResetModel.Step.Done,
        secure = true,
    ) {
        PasswordResetContent(model, onCancel = onDismiss)
    }
}

@Composable
internal fun PasswordResetContent(model: PasswordResetModel, onCancel: () -> Unit) {
    val scope = rememberCoroutineScope()
    IosSheetScaffold(
        title = tr("Recuperar contraseña"),
        onCancel = if (model.step != PasswordResetModel.Step.Done) onCancel else null,
        cancelEnabled = !model.isWorking,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            when (model.step) {
                PasswordResetModel.Step.Email -> EmailStep(model) { scope.launch { model.sendCode() } }
                PasswordResetModel.Step.Reset -> ResetStep(
                    model,
                    onResend = { scope.launch { model.sendCode() } },
                    onSubmit = { scope.launch { model.changePassword() } },
                )
                PasswordResetModel.Step.TwoFactor -> TwoFactorStep(model)
                PasswordResetModel.Step.Done -> DoneStep()
            }
        }
    }
}

@Composable
private fun EmailStep(model: PasswordResetModel, onSend: () -> Unit) {
    SheetHeader(
        Icons.Filled.Key,
        tr("¿Olvidaste tu contraseña?"),
        tr("Escribe tu correo y te enviaremos un código de 6 dígitos para crear una nueva."),
    )
    AuthTextField(
        value = model.email,
        onValueChange = { model.email = it },
        placeholder = tr("Correo"),
        imeAction = ImeAction.Send,
        onImeAction = onSend,
    )
    AlertText(model.errorMessage)
    ProminentButton(
        text = tr("Enviar código"),
        onClick = onSend,
        enabled = model.canSendFirstCode,
        isLoading = model.isSending,
    )
}

@Composable
private fun ResetStep(model: PasswordResetModel, onResend: () -> Unit, onSubmit: () -> Unit) {
    var revealed by remember { mutableStateOf(false) }
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    SheetHeader(Icons.Filled.MarkEmailUnread, tr("Revisa tu correo"), model.codeSentMessage)
    if (!model.codeVerified) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SixDigitCodeField(
                value = model.code,
                onValueChange = model::codeChanged,
                accessibilityLabel = tr("Código de 6 dígitos"),
                enabled = !model.isWorking,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TintTextButton(
                    model.resendTitle,
                    onClick = onResend,
                    enabled = model.canResend,
                    style = type.footnote.rounded().weight(FontWeight.SemiBold).monospacedDigit(),
                )
                Spacer(Modifier.weight(1f))
                TintTextButton(tr("Cambiar correo"), onClick = model::editEmail, enabled = !model.isWorking)
            }
            Text(
                tr("Puede tardar unos minutos en llegar. Revisa también la carpeta de spam o promociones."),
                style = type.caption,
                color = colors.secondaryLabel,
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("Nueva contraseña"), style = type.headline.rounded(), color = colors.label)
        AuthTextField(
            value = model.newPassword,
            onValueChange = { model.newPassword = it },
            placeholder = tr("Nueva contraseña"),
            keyboardType = KeyboardType.Password,
            isPassword = !revealed,
        )
        AuthTextField(
            value = model.confirmPassword,
            onValueChange = { model.confirmPassword = it },
            placeholder = tr("Confirma la contraseña"),
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            onImeAction = { if (model.canSubmit) onSubmit() },
            isPassword = !revealed,
        )
        Row(verticalAlignment = Alignment.Top) {
            val hint = model.passwordHint
            Text(
                hint ?: PasswordPolicy.requirementsText,
                style = type.caption,
                color = if (hint == null) colors.secondaryLabel else MonAviBrand.alert,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(8.dp))
            val label = if (revealed) tr("Ocultar contraseña") else tr("Mostrar contraseña")
            Icon(
                if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                contentDescription = null,
                tint = MonAviBrand.primary,
                modifier = Modifier
                    .size(20.dp)
                    .iosClickable(onClickLabel = label) { revealed = !revealed }
                    .semantics { contentDescription = label },
            )
        }
    }
    AlertText(model.errorMessage)
    ProminentButton(
        text = tr("Cambiar contraseña"),
        onClick = onSubmit,
        enabled = model.canSubmit,
        isLoading = model.isWorking,
    )
}

@Composable
private fun TwoFactorStep(model: PasswordResetModel) {
    SheetHeader(
        Icons.Filled.Security,
        tr("Verificación en 2 pasos"),
        tr("Para cambiar la contraseña, escribe el código de 6 dígitos de tu app de autenticación."),
    )
    SixDigitCodeField(
        value = model.twoFactorCode,
        onValueChange = model::twoFactorCodeChanged,
        accessibilityLabel = tr("Código de tu app de autenticación"),
        enabled = !model.isWorking,
    )
    if (model.isWorking) ProgressRow(tr("Verificando…"))
    AlertText(model.errorMessage)
}

@Composable
private fun DoneStep() {
    Column(
        Modifier.fillMaxWidth().padding(top = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(72.dp))
        Text(
            tr("¡Listo! Tu contraseña se cambió."),
            style = MonAviTheme.type.title3.rounded().bold(),
            color = MonAviTheme.colors.label,
            textAlign = TextAlign.Center,
        )
    }
}

/** Ícono de 44 pt del tint + título title2 bold + subtítulo secundario. */
@Composable
internal fun SheetHeader(icon: ImageVector, title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(48.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MonAviTheme.type.title2.rounded().bold(), color = MonAviTheme.colors.label)
            Text(subtitle, style = MonAviTheme.type.subheadline.rounded(), color = MonAviTheme.colors.secondaryLabel)
        }
    }
}
