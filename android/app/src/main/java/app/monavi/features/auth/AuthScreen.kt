package app.monavi.features.auth

import androidx.compose.animation.AnimatedVisibility
import app.monavi.features.security.SecureScreen
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.monavi.R
import app.monavi.core.PasswordPolicy
import app.monavi.core.i18n.tr
import app.monavi.ui.components.AuthHeaderShape
import app.monavi.ui.components.BrandLoadingView
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.RevealablePasswordField
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.rounded

/**
 * Pantalla de entrada (AuthView.swift): header con el degradado de marca y el
 * logo, "Bienvenido" y el formulario de correo. En Android no existe "Iniciar
 * sesión con Apple", así que tampoco va el separador "o con tu correo" que
 * solo existía debajo de ese botón.
 *
 * @param onHoldAuthScreen `appState.setHoldingAuthScreen(_:)`: la hoja de
 *   recuperar contraseña mantiene esta pantalla mientras dura el flujo.
 * @param animateAppearance `false` en las capturas (aparece ya puesta).
 */
@Composable
fun AuthScreen(
    onHoldAuthScreen: (Boolean) -> Unit,
    viewModel: AuthViewModel = viewModel(),
    animateAppearance: Boolean = true,
    initialShowsPasswordReset: Boolean = false,
) {
    SecureScreen()
    var showsPasswordReset by rememberSaveable { mutableStateOf(initialShowsPasswordReset) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current

    LaunchedEffect(viewModel.showsSignInOverlay) {
        if (viewModel.showsSignInOverlay) {
            // Que el teclado no se quede encima de la pantalla de carga.
            keyboard?.hide()
            focus.clearFocus()
        }
    }

    val formAlpha by animateFloatAsState(
        if (viewModel.showsSignInOverlay) 0f else 1f,
        IosMotion.easeInOut(0.35f),
        label = "authForm",
    )
    Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemBackground)) {
        AuthForm(
            viewModel = viewModel,
            animateAppearance = animateAppearance,
            onForgotPassword = {
                viewModel.clearMessages()
                showsPasswordReset = true
            },
            modifier = Modifier.graphicsLayer { alpha = formAlpha },
        )
        AnimatedVisibility(
            visible = viewModel.showsSignInOverlay,
            enter = fadeIn(IosMotion.easeInOut(0.35f)),
            exit = fadeOut(IosMotion.easeInOut(0.35f)),
        ) {
            BrandLoadingView(message = viewModel.signInOverlayMessage)
        }
    }

    if (showsPasswordReset) {
        PasswordResetSheet(
            initialEmail = viewModel.email,
            onHoldAuthScreen = onHoldAuthScreen,
            onDismiss = { showsPasswordReset = false },
        )
    }
}

@Composable
private fun AuthForm(
    viewModel: AuthViewModel,
    animateAppearance: Boolean,
    onForgotPassword: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // `appeared`: el header entra con escala 1.06 → 1 (anclado arriba) y
    // opacidad; el contenido sube 18 pt. `.easeOut(duration: 0.55)`.
    val progress = remember { Animatable(if (animateAppearance) 0f else 1f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, IosMotion.easeOut(0.55f)) }

    Column(modifier.fillMaxSize()) {
        AuthHeader(
            Modifier
                .fillMaxWidth()
                .height(280.dp)
                .graphicsLayer {
                    val p = progress.value
                    val scale = 1.06f - 0.06f * p
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    alpha = p
                },
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(start = 28.dp, end = 28.dp, top = 28.dp, bottom = 24.dp)
                .graphicsLayer {
                    alpha = progress.value
                    translationY = (1f - progress.value) * 18.dp.toPx()
                },
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    tr("Bienvenido"),
                    style = MonAviTheme.type.largeTitle.rounded().bold(),
                    color = MonAviTheme.colors.label,
                )
                Text(
                    if (viewModel.emailAuthMode == EmailAuthMode.SignUp) {
                        tr("Crea tu cuenta en segundos.")
                    } else {
                        tr("Tus gastos, tu ahorro y tus premios, en un solo lugar.")
                    },
                    style = MonAviTheme.type.subheadline.rounded(),
                    color = MonAviTheme.colors.secondaryLabel,
                )
            }
            AuthButtons(viewModel, onForgotPassword)
        }
    }
}

@Composable
private fun AuthHeader(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(AuthHeaderShape)
            .background(MonAviBrand.headerGradient),
    ) {
        Column(
            Modifier.padding(start = 28.dp, end = 28.dp, top = 64.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painterResource(R.drawable.monavi_mark_white),
                contentDescription = tr("MonAvi"),
                modifier = Modifier.size(52.dp),
            )
            Text(
                tr("Ordena. Ahorra. Avanza."),
                style = MonAviTheme.type.subheadline.rounded(),
                color = MonAviBrand.onDarkSurface.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
private fun AuthButtons(viewModel: AuthViewModel, onForgotPassword: () -> Unit) {
    val enabled = !viewModel.isSigningIn
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        EmailForm(viewModel, enabled, onForgotPassword)

        if (viewModel.isSigningIn && !viewModel.showsSignInOverlay) {
            Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
                IosActivityIndicator()
            }
        }
        viewModel.infoMessage?.let {
            Text(it, style = MonAviTheme.type.footnote, color = MonAviTheme.colors.secondaryLabel)
        }
        viewModel.errorMessage?.let {
            Text(it, style = MonAviTheme.type.footnote, color = MonAviBrand.alert)
        }
    }
}

@Composable
private fun EmailForm(viewModel: AuthViewModel, enabled: Boolean, onForgotPassword: () -> Unit) {
    val signUp = viewModel.emailAuthMode == EmailAuthMode.SignUp
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AuthTextField(
            value = viewModel.email,
            onValueChange = { if (enabled) viewModel.email = it },
            placeholder = tr("Correo"),
        )
        RevealablePasswordField(
            title = tr("Contraseña"),
            value = viewModel.password,
            onValueChange = { if (enabled) viewModel.password = it },
            imeAction = if (signUp) ImeAction.Next else ImeAction.Done,
        )
        if (signUp) {
            Text(
                PasswordPolicy.requirementsText,
                style = MonAviTheme.type.caption2,
                color = MonAviTheme.colors.secondaryLabel,
                modifier = Modifier.fillMaxWidth(),
            )
            RevealablePasswordField(
                title = tr("Confirma tu contraseña"),
                value = viewModel.confirmPassword,
                onValueChange = { if (enabled) viewModel.confirmPassword = it },
            )
        }

        ProminentButton(
            text = if (signUp) tr("Crear cuenta") else tr("Iniciar sesión"),
            onClick = viewModel::submitEmailForm,
            enabled = viewModel.isEmailFormValid && enabled,
        )

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TintTextButton(
                if (signUp) tr("¿Ya tienes cuenta? Inicia sesión") else tr("¿No tienes cuenta? Créala"),
                onClick = viewModel::toggleMode,
                enabled = enabled,
            )
            Spacer(Modifier.weight(1f))
            if (!signUp) {
                TintTextButton(tr("¿Olvidaste tu contraseña?"), onClick = onForgotPassword, enabled = enabled)
            }
        }
    }
}
