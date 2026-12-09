package app.monavi.features.security

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.monavi.core.i18n.tr
import app.monavi.features.auth.ProminentButton
import app.monavi.ui.components.BrandLoadingView
import app.monavi.ui.theme.MonAviBrand
import kotlinx.coroutines.launch

/** `BiometricLock.systemImage`: el ícono del método de desbloqueo. */
fun BiometricLock.Kind.icon(): ImageVector = when (this) {
    BiometricLock.Kind.Fingerprint, BiometricLock.Kind.Biometric -> Icons.Filled.Fingerprint
    BiometricLock.Kind.Face -> Icons.Filled.Face
    BiometricLock.Kind.ScreenLock -> Icons.Filled.Lock
    BiometricLock.Kind.None -> Icons.Filled.Fingerprint
}

/**
 * Pantalla de bloqueo y tapa de "recientes" (BiometricLockView): el mismo
 * fondo de marca que al abrir la app y, si es interactiva, el botón blanco
 * "Desbloquear con …". Al aparecer pide desbloquear sola.
 *
 * @param interactive false: solo tapa el contenido (app inactiva).
 */
@Composable
fun BiometricLockScreen(
    lock: BiometricLock,
    interactive: Boolean,
    modifier: Modifier = Modifier,
    autoUnlock: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(interactive) {
        if (interactive && autoUnlock) lock.unlock()
    }
    Box(modifier.fillMaxSize()) {
        BrandLoadingView()
        if (interactive) {
            val kind = lock.availableKind
            ProminentButton(
                text = tr("Desbloquear con %@", BiometricLock.methodName(kind)),
                onClick = { scope.launch { lock.unlock() } },
                enabled = !lock.isAuthenticating,
                height = 52.dp,
                tint = Color.White,
                contentColor = MonAviBrand.primary,
                leading = { Icon(kind.icon(), contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(20.dp)) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 32.dp, end = 32.dp, bottom = 48.dp),
            )
        }
    }
}
