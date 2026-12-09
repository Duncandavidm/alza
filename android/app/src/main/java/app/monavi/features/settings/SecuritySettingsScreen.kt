package app.monavi.features.settings

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import app.monavi.ui.theme.MonAviBrand

// Port de MonAvi/Features/Security/SecuritySettingsView.swift (la fila "Seguridad" de Ajustes).
// Solo lee y escribe la preferencia `monavi.biometricLock.enabled` (la misma clave que iOS);
// el bloqueo en sí (pedir desbloquear al abrir/volver, tapar el contenido) vive en
// features/security.

/** BiometricLock.availableKind reducido a Android. */
enum class LockKind { BIOMETRIC, DEVICE_CREDENTIAL, NONE }

internal object DeviceLock {
    fun availableKind(context: Context): LockKind {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val manager = context.getSystemService(BiometricManager::class.java)
            if (manager?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS) {
                return LockKind.BIOMETRIC
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            if (context.getSystemService(BiometricManager::class.java)?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS) {
                return LockKind.BIOMETRIC
            }
        }
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        return if (keyguard?.isDeviceSecure == true) LockKind.DEVICE_CREDENTIAL else LockKind.NONE
    }

    /** BiometricLock.methodName: "tu huella o tu rostro" / "el bloqueo de pantalla". */
    fun methodName(kind: LockKind): String = when (kind) {
        LockKind.BIOMETRIC, LockKind.NONE -> "tu huella o tu rostro"
        LockKind.DEVICE_CREDENTIAL -> "el bloqueo de pantalla"
    }

    fun icon(kind: LockKind): ImageVector = if (kind == LockKind.DEVICE_CREDENTIAL) Icons.Filled.Lock else Icons.Filled.Fingerprint
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
internal fun SecuritySettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = rememberSettingsPreferences()
    val kind = remember { DeviceLock.availableKind(context) }
    // Sin decisión guardada -> apagado; nunca encendido en un teléfono sin bloqueo.
    var isEnabled by remember { mutableStateOf(prefs.biometricLockEnabled && kind != LockKind.NONE) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun finish(ok: Boolean) {
        isSaving = false
        if (ok) {
            isEnabled = true
            prefs.biometricLockEnabled = true
        } else {
            errorMessage = "No se pudo verificar tu identidad. Intenta de nuevo."
        }
    }

    // Android 8–9: la pantalla de confirmación del bloqueo del sistema.
    val credentialLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        finish(it.resultCode == Activity.RESULT_OK)
    }

    fun authenticateThenEnable() {
        isSaving = true
        errorMessage = null
        val reason = "Activa el desbloqueo de MonAvi"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val builder = BiometricPrompt.Builder(context).setTitle(reason)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }
            builder.build().authenticate(
                CancellationSignal(),
                ContextCompat.getMainExecutor(context),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = finish(true)
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = finish(false)
                },
            )
        } else {
            val keyguard = context.getSystemService(KeyguardManager::class.java)
            @Suppress("DEPRECATION")
            val intent = keyguard?.createConfirmDeviceCredentialIntent(reason, null)
            if (intent != null && context.findActivity() != null) credentialLauncher.launch(intent) else finish(false)
        }
    }

    SecuritySettingsContent(
        kind = kind,
        isEnabled = isEnabled,
        isSaving = isSaving,
        errorMessage = errorMessage,
        onBack = onBack,
        onToggle = { newValue ->
            if (newValue) {
                authenticateThenEnable()
            } else {
                errorMessage = null
                isEnabled = false
                prefs.biometricLockEnabled = false
            }
        },
    )
}

@Composable
fun SecuritySettingsContent(
    kind: LockKind,
    isEnabled: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    onBack: (() -> Unit)?,
    onToggle: (Boolean) -> Unit,
) {
    val isAvailable = kind != LockKind.NONE
    val method = DeviceLock.methodName(kind)
    SettingsPage(title = "Seguridad", onBack = onBack) {
        SettingsSection(
            header = "Acceso rápido y seguro",
            footer = if (isAvailable) {
                "Cada vez que abres MonAvi o vuelves a ella, te pide $method. Si no funciona, puedes usar el bloqueo de pantalla de tu teléfono. Mientras cambias de app, tu información queda oculta."
            } else {
                "Configura tu huella, tu rostro o un bloqueo de pantalla en los Ajustes de tu teléfono para usar esta opción."
            },
        ) {
            ToggleRow(
                "Desbloquear con $method",
                isEnabled,
                onToggle,
                icon = DeviceLock.icon(kind),
                enabled = isAvailable && !isSaving,
            )
        }
        if (errorMessage != null) {
            SettingsSection { TextRow(errorMessage, color = MonAviBrand.alert, small = true) }
        }
    }
}
