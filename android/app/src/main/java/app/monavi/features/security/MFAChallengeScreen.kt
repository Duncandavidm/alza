package app.monavi.features.security

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.monavi.core.i18n.tr
import app.monavi.features.auth.AuthGateway
import app.monavi.features.auth.ProminentButton
import app.monavi.features.auth.SupabaseAuthGateway
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.rounded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Estado de MFAChallengeView. */
class MFAChallengeModel(private val gateway: AuthGateway = SupabaseAuthGateway) {
    var code by mutableStateOf("")
    var isVerifying by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    val canVerify: Boolean get() = code.length == 6 && !isVerifying

    /** true si el código se aceptó (la raíz vuelve a leer el estado de MFA). */
    suspend fun verify(): Boolean {
        isVerifying = true
        errorMessage = null
        try {
            val factorId = gateway.firstVerifiedFactorId()
            if (factorId == null) {
                errorMessage = tr("No se encontró tu factor de verificación.")
                return false
            }
            gateway.verifyMfa(factorId, code)
            return true
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            errorMessage = tr("Código incorrecto o expirado. Intenta de nuevo.")
            return false
        } finally {
            isVerifying = false
        }
    }
}

/**
 * Se muestra después de un login cuando la cuenta tiene verificación en 2
 * pasos (MFAChallengeView.swift). No hay forma de saltarla: o completa el
 * código o cierra sesión.
 */
@Composable
fun MFAChallengeScreen(
    onVerified: suspend () -> Unit,
    onSignOut: suspend () -> Unit,
    model: MFAChallengeModel = remember { MFAChallengeModel() },
) {
    SecureScreen()
    val scope = rememberCoroutineScope()
    var isSigningOut by remember { mutableStateOf(false) }
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.systemBackground)
            .safeDrawingPadding()
            .imePadding()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Icon(Icons.Filled.Security, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(52.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Verificación en 2 pasos"), style = type.title3.rounded().bold(), color = colors.label)
            Text(
                tr("Escribe el código de 6 dígitos de tu app de autenticación."),
                style = type.subheadline,
                color = colors.secondaryLabel,
                textAlign = TextAlign.Center,
            )
        }
        val fieldStyle = type.title2.monospacedDigit().copy(textAlign = TextAlign.Center)
        Box(
            Modifier
                .padding(horizontal = 40.dp)
                .fillMaxWidth()
                .clip(MonAviShapes.card)
                .background(colors.secondarySystemBackground)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (model.code.isEmpty()) {
                Text(tr("Código de 6 dígitos"), style = fieldStyle, color = colors.tertiaryLabel, modifier = Modifier.fillMaxWidth())
            }
            BasicTextField(
                value = model.code,
                onValueChange = { model.code = it.filter(Char::isDigit).take(6) },
                singleLine = true,
                textStyle = fieldStyle.copy(color = colors.label),
                cursorBrush = SolidColor(MonAviBrand.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = tr("Código de 6 dígitos") },
            )
        }
        model.errorMessage?.let {
            Text(it, style = type.footnote, color = MonAviBrand.alert, textAlign = TextAlign.Center)
        }
        ProminentButton(
            text = tr("Verificar"),
            onClick = { scope.launch { if (model.verify()) onVerified() } },
            enabled = model.canVerify || model.isVerifying,
            isLoading = model.isVerifying,
            height = 36.dp,
            textStyle = type.body,
            modifier = Modifier.padding(horizontal = 40.dp),
        )
        Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
            if (isSigningOut) {
                IosActivityIndicator()
            } else {
                Text(
                    tr("Cerrar sesión"),
                    style = type.footnote,
                    color = colors.systemRed,
                    modifier = Modifier.iosClickable {
                        scope.launch {
                            isSigningOut = true
                            try { onSignOut() } finally { isSigningOut = false }
                        }
                    },
                )
            }
        }
        Spacer(Modifier.weight(2f))
    }
}
