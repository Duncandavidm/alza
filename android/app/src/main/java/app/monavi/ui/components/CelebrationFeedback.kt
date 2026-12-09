package app.monavi.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import app.monavi.R

/**
 * Vibración + sonido corto (Core/CelebrationFeedback.swift). Mismas secuencias que iOS:
 * - `UINotificationFeedbackGenerator.success` → CONFIRM (o doble toque).
 * - `UIImpactFeedbackGenerator(intensity:)` → pulso corto con esa amplitud.
 * Los sonidos son los mismos .wav de iOS (`res/raw`) y, como allá, respetan el modo
 * silencio: solo suenan con el timbre en modo normal.
 */
class CelebrationFeedback internal constructor(
    private val context: Context,
    private val view: View,
) {
    private val handler = Handler(Looper.getMainLooper())

    /** Entra un pago: éxito + "cha-ching". */
    fun playIncome() {
        success()
        MonAviSounds.play(context, R.raw.income_chime)
    }

    /** Fiesta (onboarding, meta, mes en presupuesto): éxito, sonido y 5 golpecitos cada 75 ms. */
    fun playCelebration() {
        success()
        MonAviSounds.play(context, R.raw.monavi_celebration)
        impacts(listOf(0.6f, 0.7f, 0.8f, 0.9f, 1.0f), intervalMs = 75, pulseMs = 12)
    }

    /** Canje: éxito, "cha-ching" y billetes cayendo (4 golpes cada 140 ms, rígidos). */
    fun playRedemption() {
        success()
        MonAviSounds.play(context, R.raw.income_chime)
        impacts(listOf(0.9f, 0.7f, 0.5f, 0.35f), intervalMs = 140, pulseMs = 8)
    }

    /** `.sensoryFeedback(.selection)`: tic de selección (teclado de monto, pickers). */
    fun selection() {
        val constant = if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK
        view.performHapticFeedback(constant)
    }

    private fun success() {
        if (Build.VERSION.SDK_INT >= 30) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else if (Build.VERSION.SDK_INT >= 29) {
            vibrator()?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    private fun impacts(intensities: List<Float>, intervalMs: Long, pulseMs: Long) {
        val vibrator = vibrator() ?: return
        intensities.forEachIndexed { index, intensity ->
            handler.postDelayed({
                runCatching {
                    val amplitude = if (vibrator.hasAmplitudeControl()) (intensity * 255).toInt().coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                    vibrator.vibrate(VibrationEffect.createOneShot(pulseMs, amplitude))
                }
            }, intervalMs * (index + 1))
        }
    }

    private fun vibrator(): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }.getOrNull()?.takeIf { it.hasVibrator() }
}

@Composable
fun rememberCelebrationFeedback(): CelebrationFeedback {
    val context = LocalContext.current
    val view = LocalView.current
    return remember(context, view) {
        MonAviSounds.preload(context)
        CelebrationFeedback(context.applicationContext ?: context, view)
    }
}

/** Sonidos cortos de UI precargados (como `AudioServicesCreateSystemSoundID`). */
internal object MonAviSounds {
    private var pool: SoundPool? = null
    private val ids = mutableMapOf<Int, Int>()
    private val loaded = mutableSetOf<Int>()

    fun preload(context: Context) {
        if (pool != null) return
        runCatching {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val created = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attributes).build()
            created.setOnLoadCompleteListener { _, sampleId, status -> if (status == 0) loaded += sampleId }
            pool = created
            val app = context.applicationContext ?: context
            listOf(R.raw.income_chime, R.raw.monavi_celebration, R.raw.monavi_alert).forEach { res ->
                ids[res] = created.load(app, res, 1)
            }
        }
    }

    fun play(context: Context, res: Int) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        // Igual que el switch de silencio de iPhone: en silencio o vibración no suena.
        if (audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        preload(context)
        val id = ids[res] ?: return
        if (id in loaded) pool?.play(id, 1f, 1f, 1, 0, 1f)
    }
}
