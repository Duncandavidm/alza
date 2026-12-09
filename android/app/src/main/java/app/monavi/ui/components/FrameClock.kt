package app.monavi.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos

/**
 * Tiempo en segundos que avanza cada cuadro: el `TimelineView(.animation)` de SwiftUI.
 * - `absolute = true`: segundos de reloj (como `timeIntervalSinceReferenceDate`, las capas
 *   continuas de billetes y el carrusel).
 * - `absolute = false`: segundos desde que apareció (como `Date().timeIntervalSince(start)`).
 * Con `running = false` se queda quieto (Reducir movimiento).
 */
@Composable
internal fun rememberFrameTime(absolute: Boolean, running: Boolean = true): State<Double> {
    val time = remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(absolute, running) {
        if (!running) return@LaunchedEffect
        var startNanos = -1L
        val wallOffset = if (absolute) (System.currentTimeMillis() % 86_400_000L) / 1000.0 else 0.0
        while (true) {
            withFrameNanos { now ->
                if (startNanos < 0) startNanos = now
                time.doubleValue = wallOffset + (now - startNanos) / 1_000_000_000.0
            }
        }
    }
    return time
}
