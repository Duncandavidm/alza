package app.monavi.features.security

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.monavi.core.i18n.tr
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.IosSwitch
import app.monavi.ui.components.LargeNavigationTitle
import app.monavi.ui.components.ListRow
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import kotlinx.coroutines.launch

/** Textos de Ajustes > Seguridad (adaptados: en iOS hablan de "tu iPhone"). */
object SecuritySettingsText {
    val HEADER get() = tr("Acceso rápido y seguro")
    val VERIFY_ERROR get() = tr("No se pudo verificar tu identidad. Intenta de nuevo.")

    fun toggleTitle(methodName: String) = tr("Desbloquear con %@", methodName)

    fun footer(isAvailable: Boolean, methodName: String): String = if (isAvailable) {
        tr("Cada vez que abres MonAvi o vuelves a ella, te pide %@. Si no funciona, puedes usar el PIN, patrón o contraseña de tu teléfono. Mientras cambias de app, tu información queda oculta.", methodName)
    } else {
        tr("Configura tu huella, tu rostro o un bloqueo de pantalla en los Ajustes de tu teléfono para usar esta opción.")
    }
}

/**
 * Ajustes > Seguridad (SecuritySettingsView.swift): el interruptor de
 * desbloqueo con huella / rostro. Lo abre Ajustes (otro grupo).
 */
@Composable
fun SecuritySettingsScreen(
    modifier: Modifier = Modifier,
    lock: BiometricLock = BiometricLock.get(LocalContext.current),
) {
    val scope = rememberCoroutineScope()
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val kind = lock.availableKind
    val isAvailable = kind != BiometricLock.Kind.None
    val method = BiometricLock.methodName(kind)
    Column(
        modifier
            .fillMaxSize()
            .background(MonAviTheme.colors.systemGroupedBackground)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        LargeNavigationTitle(tr("Seguridad"))
        GroupedSection(
            header = SecuritySettingsText.HEADER,
            footer = SecuritySettingsText.footer(isAvailable, method),
        ) {
            ListRow(
                title = SecuritySettingsText.toggleTitle(method),
                icon = kind.icon(),
                trailing = {
                    IosSwitch(
                        checked = lock.isEnabled,
                        onCheckedChange = { newValue ->
                            scope.launch {
                                isSaving = true
                                errorMessage = null
                                val ok = lock.setEnabled(newValue)
                                isSaving = false
                                if (!ok) errorMessage = SecuritySettingsText.VERIFY_ERROR
                            }
                        },
                        enabled = isAvailable && !isSaving,
                    )
                },
            )
        }
        errorMessage?.let {
            GroupedSection(modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    it,
                    style = MonAviTheme.type.footnote,
                    color = MonAviBrand.alert,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}
