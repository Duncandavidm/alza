package app.monavi.features.security

import android.app.KeyguardManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.monavi.core.i18n.tr
import kotlinx.coroutines.suspendCancellableCoroutine
import java.lang.ref.WeakReference
import kotlin.coroutines.resume

/**
 * Bloqueo de la app con huella / rostro (o el bloqueo de pantalla si la
 * biometría falla), como BiometricLock.swift. Apagado por defecto: cada
 * persona lo activa en Ajustes > Seguridad.
 * - Al abrir la app con sesión iniciada, pide desbloquear.
 * - Al volver a la app desde otra app o la pantalla de inicio, también.
 * - Mientras la app no está activa (recientes), tapa el contenido.
 */
class BiometricLock internal constructor(
    private val store: Store,
    private val availability: () -> Kind,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    /** Qué puede usar este teléfono. */
    enum class Kind { Fingerprint, Face, Biometric, ScreenLock, None }

    /** Donde se guarda la decisión (SharedPreferences en la app, memoria en las pruebas). */
    interface Store {
        fun enabled(): Boolean?
        fun setEnabled(value: Boolean)
    }

    /** Muestra el diálogo del sistema; true si la persona se autenticó. */
    fun interface Authenticator {
        suspend fun authenticate(reason: String): Boolean
    }

    var isEnabled by mutableStateOf(false)
        private set
    var isLocked by mutableStateOf(false)
        private set
    var isAuthenticating by mutableStateOf(false)
        private set

    /** Lo pone MainActivity (BiometricPrompt necesita la FragmentActivity viva). */
    var authenticator: Authenticator? = null

    private var backgroundedAt: Long? = null

    init {
        // Sin decisión guardada -> apagado. Nunca en un teléfono sin huella,
        // rostro ni bloqueo de pantalla: no habría con qué desbloquear.
        val enabled = (store.enabled() ?: false) && availability() != Kind.None
        isEnabled = enabled
        isLocked = enabled
    }

    val availableKind: Kind get() = availability()
    val isAvailable: Boolean get() = availableKind != Kind.None
    val methodName: String get() = methodName(availableKind)

    /** Activa o desactiva. Para activar pide autenticar primero. */
    suspend fun setEnabled(enabled: Boolean): Boolean {
        if (enabled && !authenticate(tr("Activa el desbloqueo de MonAvi"))) return false
        isEnabled = enabled
        store.setEnabled(enabled)
        if (!enabled) isLocked = false
        return true
    }

    /** La persona acaba de iniciar sesión: no se le pide desbloquear. */
    fun clearAfterSignIn() {
        isLocked = false
        backgroundedAt = null
    }

    suspend fun unlock() {
        if (!isLocked || isAuthenticating) return
        if (authenticate(tr("Desbloquea MonAvi"))) isLocked = false
    }

    /**
     * `.background` de scenePhase (ON_STOP de la actividad). Se ignora
     * mientras el diálogo del sistema está arriba: el PIN/patrón abre otra
     * actividad y eso no es "salir de la app".
     */
    fun onBackground() {
        if (!isEnabled || isAuthenticating) return
        if (backgroundedAt == null) backgroundedAt = nowMs()
    }

    /** `.active` de scenePhase (ON_START de la actividad). */
    fun onForeground() {
        if (!isEnabled) return
        val since = backgroundedAt
        if (since != null && nowMs() - since >= GRACE_MS) isLocked = true
        backgroundedAt = null
    }

    private suspend fun authenticate(reason: String): Boolean {
        val auth = authenticator ?: return false
        isAuthenticating = true
        return try {
            auth.authenticate(reason)
        } catch (_: Exception) {
            false
        } finally {
            isAuthenticating = false
        }
    }

    companion object {
        const val ENABLED_KEY = "monavi.biometricLock.enabled"
        const val GRACE_MS = 0L

        @Volatile private var instance: BiometricLock? = null

        fun get(context: Context): BiometricLock = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                val prefs = app.getSharedPreferences("monavi", Context.MODE_PRIVATE)
                BiometricLock(PrefsStore(prefs), { detectKind(app) }).also { instance = it }
            }
        }

        fun methodName(kind: Kind): String = when (kind) {
            Kind.Fingerprint -> tr("tu huella")
            Kind.Face -> tr("tu rostro")
            Kind.Biometric -> tr("tu huella o rostro")
            Kind.ScreenLock -> tr("el bloqueo de pantalla")
            Kind.None -> tr("tu huella")
        }

        fun detectKind(context: Context): Kind {
            val manager = BiometricManager.from(context)
            if (manager.canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS) {
                val pm = context.packageManager
                val fingerprint = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
                val face = Build.VERSION.SDK_INT >= 29 && pm.hasSystemFeature(PackageManager.FEATURE_FACE)
                return when {
                    fingerprint && !face -> Kind.Fingerprint
                    face && !fingerprint -> Kind.Face
                    else -> Kind.Biometric
                }
            }
            val keyguard = context.getSystemService(KeyguardManager::class.java)
            return if (keyguard?.isDeviceSecure == true) Kind.ScreenLock else Kind.None
        }
    }
}

private class PrefsStore(private val prefs: SharedPreferences) : BiometricLock.Store {
    override fun enabled(): Boolean? =
        if (prefs.contains(BiometricLock.ENABLED_KEY)) prefs.getBoolean(BiometricLock.ENABLED_KEY, false) else null

    override fun setEnabled(value: Boolean) {
        prefs.edit().putBoolean(BiometricLock.ENABLED_KEY, value).apply()
    }
}

/**
 * `LAContext.evaluatePolicy(.deviceOwnerAuthentication)`: BiometricPrompt con
 * huella/rostro y, si falla, el PIN/patrón/contraseña del teléfono.
 */
class BiometricPromptAuthenticator(activity: FragmentActivity) : BiometricLock.Authenticator {
    private val activityRef = WeakReference(activity)

    override suspend fun authenticate(reason: String): Boolean {
        val activity = activityRef.get() ?: return false
        return suspendCancellableCoroutine { cont ->
            val prompt = BiometricPrompt(
                activity,
                ContextCompat.getMainExecutor(activity),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (cont.isActive) cont.resume(false)
                    }
                    // onAuthenticationFailed: un intento fallido; el diálogo sigue abierto.
                },
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(reason)
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build()
            prompt.authenticate(info)
            cont.invokeOnCancellation { prompt.cancelAuthentication() }
        }
    }
}
