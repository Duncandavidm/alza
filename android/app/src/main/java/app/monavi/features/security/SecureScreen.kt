package app.monavi.features.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * Mientras esta pantalla está a la vista, Android no deja hacer capturas ni
 * grabar la pantalla (contraseñas, códigos de verificación, exportar datos).
 * Al salir se quita, así el resto de la app funciona como siempre.
 */
@Composable
fun SecureScreen() {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(activity) {
        SecureScreenCount.acquire(activity)
        onDispose { SecureScreenCount.release(activity) }
    }
}

/** Varias pantallas seguras pueden estar a la vez (p. ej. durante una transición). */
private object SecureScreenCount {
    private var count = 0

    fun acquire(activity: Activity) {
        count += 1
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun release(activity: Activity) {
        count = (count - 1).coerceAtLeast(0)
        if (count == 0) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
