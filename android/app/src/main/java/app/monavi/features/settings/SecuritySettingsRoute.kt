package app.monavi.features.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.monavi.features.security.BiometricLock
import app.monavi.features.security.SecuritySettingsScreen
import app.monavi.ui.theme.MonAviTheme
import app.monavi.core.i18n.tr

/**
 * Ajustes > Seguridad: la pantalla es la de features/security (grupo A, con [BiometricLock] y su
 * clave `monavi.biometricLock.enabled`). Aquí solo se le pone la barra con el botón atrás de la
 * pila de Ajustes y el gesto atrás del sistema.
 */
@Composable
internal fun SecuritySettingsRoute(
    onBack: () -> Unit,
    lock: BiometricLock = BiometricLock.get(LocalContext.current),
) {
    BackHandler(onBack = onBack)
    Column(
        Modifier
            .fillMaxSize()
            .background(MonAviTheme.colors.systemGroupedBackground)
            .statusBarsPadding(),
    ) {
        // Barra sin título inline: el título grande "Seguridad" lo pone la pantalla de seguridad.
        SettingsNavBar(tr("Seguridad"), onBack, large = true, collapse = 0f)
        SecuritySettingsScreen(Modifier.weight(1f), lock)
    }
}
