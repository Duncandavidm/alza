package app.monavi.system.device

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import java.util.UUID

/**
 * Port de MonAvi/Core/DeviceIdentity.swift: un id estable de este teléfono para
 * la revisión de muchas cuentas en el mismo dispositivo (register_device, 0100).
 *
 * iOS lo guarda en el llavero (sobrevive reinstalar). En Android se usa
 * ANDROID_ID, que ya es propio de la app y del usuario del teléfono, sobrevive
 * reinstalar y solo cambia al restablecer de fábrica. No identifica a la
 * persona ni sirve a otras apps. Si no lo hay, un UUID guardado.
 */
object DeviceIdentity {
    private const val PREFS = "monavi_device"
    private const val KEY = "device-id"

    @Volatile private var cached: String? = null
    @Volatile private var appContext: Context? = null

    fun install(context: Context) {
        appContext = context.applicationContext
    }

    /** "android-<16 hex>" (16 a 80 caracteres, lo que acepta register_device); null antes de install. */
    val id: String?
        get() {
            cached?.let { return it }
            val context = appContext ?: return null
            return resolve(context).also { cached = it }
        }

    @SuppressLint("HardwareIds")
    private fun resolve(context: Context): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim()
        if (!androidId.isNullOrEmpty() && androidId != "9774d56d682e549c") return "android-$androidId"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY, null)?.let { return it }
        val fresh = "android-${UUID.randomUUID()}"
        prefs.edit().putString(KEY, fresh).apply()
        return fresh
    }
}
