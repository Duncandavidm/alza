package app.monavi.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import kotlin.math.PI
import kotlin.math.sqrt

/**
 * Las curvas de animación de SwiftUI con sus mismos parámetros, para que los tiempos
 * coincidan con iOS. Conversión de resortes (masa 1):
 * - `.spring(response:, dampingFraction:)` → rigidez = (2π / response)², amortiguación = dampingFraction.
 * - `.interpolatingSpring(stiffness:, damping:)` → amortiguación = damping / (2·√stiffness).
 * - `.snappy(duration:)` = resorte con response = duration y rebote 0.15.
 */
object IosMotion {
    val easeInOutCurve = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
    val easeOutCurve = CubicBezierEasing(0f, 0f, 0.58f, 1f)
    val easeInCurve = CubicBezierEasing(0.42f, 0f, 1f, 1f)

    /** Duración por defecto de `.easeInOut` / `.easeOut` / `.easeIn` en SwiftUI. */
    const val DEFAULT_DURATION_MS = 350

    fun <T> spring(response: Float = 0.55f, dampingFraction: Float = 0.825f): SpringSpec<T> {
        val omega = 2f * PI.toFloat() / response
        return spring(dampingRatio = dampingFraction, stiffness = omega * omega)
    }

    fun <T> interpolatingSpring(stiffness: Float, damping: Float): SpringSpec<T> =
        spring(dampingRatio = damping / (2f * sqrt(stiffness)), stiffness = stiffness)

    fun <T> snappy(duration: Float = 0.5f): SpringSpec<T> = spring(response = duration, dampingFraction = 0.85f)

    fun <T> easeInOut(durationSeconds: Float = 0.35f, delaySeconds: Float = 0f): FiniteAnimationSpec<T> =
        tween((durationSeconds * 1000).toInt(), (delaySeconds * 1000).toInt(), easeInOutCurve)

    fun <T> easeOut(durationSeconds: Float = 0.35f, delaySeconds: Float = 0f): FiniteAnimationSpec<T> =
        tween((durationSeconds * 1000).toInt(), (delaySeconds * 1000).toInt(), easeOutCurve)

    fun <T> easeIn(durationSeconds: Float = 0.35f, delaySeconds: Float = 0f): FiniteAnimationSpec<T> =
        tween((durationSeconds * 1000).toInt(), (delaySeconds * 1000).toInt(), easeInCurve)

    /** `PressableButtonStyle` / `.pressable()`: spring(response: 0.25, dampingFraction: 0.6). */
    fun <T> press(): SpringSpec<T> = spring(response = 0.25f, dampingFraction = 0.6f)
}

/**
 * `@Environment(\.accessibilityReduceMotion)`: en Android, "Quitar animaciones"
 * (escala de animación del sistema en 0).
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    val inspection = LocalInspectionMode.current
    return remember(context) {
        if (inspection) return@remember false
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}
