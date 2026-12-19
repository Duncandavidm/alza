package app.monavi.ui

import android.app.Activity
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import app.monavi.core.i18n.tr
import app.monavi.features.auth.AuthScreen
import app.monavi.features.auth.ProminentButton
import app.monavi.features.auth.TintTextButton
import app.monavi.features.onboarding.OnboardingScreen
import app.monavi.features.paywall.PaywallScreen
import app.monavi.features.security.BiometricLock
import app.monavi.features.security.BiometricLockScreen
import app.monavi.features.security.MFAChallengeScreen
import app.monavi.ui.components.BrandLoadingView
import app.monavi.ui.main.MainScreen
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import kotlinx.coroutines.launch

/**
 * La raíz (App/RootView.swift): carga → entrar → 2 pasos → onboarding →
 * paywall → la app, con el bloqueo con huella encima.
 */
@Composable
fun AppRoot(appState: AppState = viewModel()) {
    val context = LocalContext.current
    val lock = remember(context) { BiometricLock.get(context) }
    val screen = appState.screen
    var isActive by remember { mutableStateOf(true) }

    // Ciclo de vida (scenePhase): al ir al fondo se bloquea; al volver, se pide desbloquear.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, lock) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> lock.onBackground()
                Lifecycle.Event.ON_START -> lock.onForeground()
                Lifecycle.Event.ON_PAUSE -> isActive = false
                Lifecycle.Event.ON_RESUME -> isActive = true
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Recién inició sesión con su clave: no pedir la huella encima.
    var previousScreen by remember { mutableStateOf(screen) }
    LaunchedEffect(screen) {
        if (previousScreen == RootScreen.Auth && screen != RootScreen.Auth) lock.clearAfterSignIn()
        previousScreen = screen
    }

    // "Recientes" nunca muestra la foto de la app (saldos, montos), con o sin bloqueo (API 33+).
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) (context as? Activity)?.setRecentsScreenshotEnabled(false)
    }

    CompositionLocalProvider(LocalAppState provides appState) {
        Box(Modifier.fillMaxSize()) {
          // Idioma nuevo (Ajustes > Idioma): toda la app se vuelve a armar en ese idioma, como recién abierta.
          key(appState.languageRevision) {
            AnimatedContent(
                targetState = screen,
                transitionSpec = { fadeIn(IosMotion.easeInOut(0.35f)) togetherWith fadeOut(IosMotion.easeInOut(0.35f)) },
                label = "rootScreen",
            ) { target ->
                when (target) {
                    RootScreen.Loading -> Loading()
                    RootScreen.Auth -> AuthScreen(onHoldAuthScreen = appState::holdAuthScreen)
                    RootScreen.MfaChallenge -> MFAChallengeScreen(
                        onVerified = { appState.refreshMFAStatus() },
                        onSignOut = { appState.signOut() },
                    )
                    RootScreen.Onboarding -> OnboardingScreen(
                        userId = appState.currentUserId,
                        offersCountryChoice = appState.offersCountryChoice,
                        onApplyCountry = appState::applyCountry,
                        onStartFresh = appState::startFreshOnThisDevice,
                        onCompleted = appState::markOnboardingCompleted,
                    )
                    RootScreen.Paywall -> PaywallScreen(
                        userId = appState.currentUserId,
                        onEntitlementMayHaveChanged = { appState.refreshSubscriptionStatus() },
                        onSignOut = { appState.signOut() },
                    )
                    // País/moneda nuevos: se redibuja todo con la moneda nueva.
                    RootScreen.Dashboard -> key(appState.country) { MainScreen() }
                    RootScreen.LoadFailed -> StartupErrorScreen(
                        onRetry = { appState.retryLoading() },
                        onSignOut = { appState.signOut() },
                    )
                }
            }
          }
            AnimatedVisibility(
                visible = appState.isRestartingForLanguage,
                enter = fadeIn(IosMotion.easeInOut(0.3f)),
                exit = fadeOut(IosMotion.easeInOut(0.3f)),
            ) {
                BrandLoadingView()
            }

            // Bloqueo con huella (Ajustes > Seguridad). Nunca encima de la
            // pantalla de error: "Cerrar sesión" tiene que quedar a mano.
            val lockApplies = lock.isEnabled && screen != RootScreen.Auth && screen != RootScreen.Loading && screen != RootScreen.LoadFailed
            AnimatedVisibility(
                visible = lockApplies && lock.isLocked,
                enter = fadeIn(IosMotion.easeInOut(0.25f)),
                exit = fadeOut(IosMotion.easeInOut(0.25f)),
            ) {
                BiometricLockScreen(lock = lock, interactive = true)
            }
            if (lockApplies && !lock.isLocked && !isActive) {
                BiometricLockScreen(lock = lock, interactive = false)
            } else if (!lockApplies && !isActive && Build.VERSION.SDK_INT < 33 && !lock.isAuthenticating &&
                (screen == RootScreen.Dashboard || screen == RootScreen.Onboarding)
            ) {
                // Android 12 o menos (sin setRecentsScreenshotEnabled): se tapan los montos al salir.
                BiometricLockScreen(lock = lock, interactive = false)
            }
        }
    }
}

/** Arranque y espera de sesión: la pantalla de carga de marca, como en iOS. */
@Composable
fun Loading() {
    BrandLoadingView()
}

/**
 * No se pudo terminar de cargar la cuenta al abrir la app (p. ej. sin
 * conexión): siempre hay salida (StartupErrorView).
 */
@Composable
fun StartupErrorScreen(onRetry: suspend () -> Unit, onSignOut: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    var isWorking by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        BrandLoadingView(message = tr("No pudimos cargar tu cuenta"))
        Column(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(start = 32.dp, end = 32.dp, bottom = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.weight(1f))
            Text(
                tr("Revisa tu conexión a internet e inténtalo de nuevo."),
                style = MonAviTheme.type.footnote,
                color = MonAviBrand.onDarkSurface.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
            )
            ProminentButton(
                text = tr("Reintentar"),
                onClick = {
                    scope.launch {
                        isWorking = true
                        onRetry()
                        isWorking = false
                    }
                },
                enabled = !isWorking,
                height = 52.dp,
                tint = Color.White,
                contentColor = MonAviBrand.primary,
            )
            TintTextButton(
                text = tr("Cerrar sesión"),
                onClick = {
                    scope.launch {
                        isWorking = true
                        onSignOut()
                        isWorking = false
                    }
                },
                enabled = !isWorking,
                style = MonAviTheme.type.subheadline.rounded(),
                color = MonAviBrand.onDarkSurface,
            )
        }
    }
}
