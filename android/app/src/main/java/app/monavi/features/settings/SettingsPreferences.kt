package app.monavi.features.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Lo que en iOS es `UserDefaults.standard` / `@AppStorage` para Ajustes. Mismas claves que iOS,
 * guardadas en las SharedPreferences por defecto de la app (`<paquete>_preferences`, el mismo
 * archivo que usa `PreferenceManager`). Otras pantallas (Hoy, el bloqueo de features/security,
 * los recordatorios) leen las mismas claves.
 *
 * Se escriben con su tipo nativo (Boolean / Int); al leer también se acepta el texto "true"/"3"
 * por si otro módulo las guarda como String (core.KeyValueStore).
 */
object SettingsKeys {
    /** SettingsView: `@AppStorage("isAdvancedMode")`. */
    const val ADVANCED_MODE = "isAdvancedMode"
    /** DayJournalView / SettingsView: ocultar «Tu ahorro» en Hoy. */
    const val HIDE_SAVINGS_CARD_IN_HOY = "monavi.hideSavingsCardInHoy"
    const val HIDE_BUDGET_INVITE_IN_HOY = "monavi.hideBudgetInviteInHoy"
    const val HIDE_WELCOME_MISSION_IN_HOY = "monavi.hideWelcomeMissionInHoy"

    /** NotificationManager.reminderLeadDaysKey (1...7, por defecto 3). */
    const val REMINDER_LEAD_DAYS = "reminderLeadDays"
    const val DEFAULT_LEAD_DAYS = 3
    val LEAD_DAYS_RANGE = 1..7

    /** NotificationManager.dailyLogReminderKey (por defecto true). */
    const val DAILY_LOG_REMINDER = "dailyLogReminderEnabled"
    /** NotificationManager.dailyLogTimeKey: minutos desde la medianoche (por defecto 8:00 p. m.). */
    const val DAILY_LOG_TIME = "dailyLogReminderMinutes"
    const val DEFAULT_DAILY_LOG_MINUTES = 20 * 60

    /** BiometricLock.enabledKey (lo lee el bloqueo de features/security). */
    const val BIOMETRIC_LOCK_ENABLED = "monavi.biometricLock.enabled"

    /** AppLanguage (App Group de iOS): "es" / "en". */
    const val LANGUAGE = "monavi.language"

    /** Solo Android: ya se pidió el permiso de notificaciones una vez (para distinguir "sin decidir" de "negado"). */
    const val NOTIFICATIONS_PERMISSION_ASKED = "monavi.android.notificationsPermissionAsked"

    /** MarketStudyConsentPrompt: ya se mostró el consentimiento a este usuario. */
    fun marketStudyPrompted(userId: String) = "marketStudyConsentPrompted-${userId.uppercase()}"

    /** NotificationManager.clampedDailyLogMinutes: fuera de 0...1439 vuelve a las 8 p. m. */
    fun clampedDailyLogMinutes(minutes: Int): Int =
        if (minutes in 0 until 24 * 60) minutes else DEFAULT_DAILY_LOG_MINUTES

    /** NotificationManager.reminderLeadDays: 0 o nada guardado -> 3. */
    fun normalizedLeadDays(stored: Int?): Int = if (stored != null && stored > 0) stored else DEFAULT_LEAD_DAYS
}

/** Acceso tipado a las preferencias de Ajustes. */
class SettingsPreferences(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE),
    )

    fun bool(key: String, default: Boolean): Boolean = when (val v = prefs.all[key]) {
        is Boolean -> v
        is String -> v.toBooleanStrictOrNull() ?: default
        is Int -> v != 0
        else -> default
    }

    fun int(key: String): Int? = when (val v = prefs.all[key]) {
        is Int -> v
        is Long -> v.toInt()
        is String -> v.toIntOrNull() ?: v.toDoubleOrNull()?.toInt()
        is Float -> v.toInt()
        else -> null
    }

    fun string(key: String): String? = prefs.all[key]?.toString()

    fun putBool(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    fun putInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()
    fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()

    var isAdvancedMode: Boolean
        get() = bool(SettingsKeys.ADVANCED_MODE, false)
        set(value) = putBool(SettingsKeys.ADVANCED_MODE, value)

    var reminderLeadDays: Int
        get() = SettingsKeys.normalizedLeadDays(int(SettingsKeys.REMINDER_LEAD_DAYS))
        set(value) = putInt(SettingsKeys.REMINDER_LEAD_DAYS, value.coerceIn(SettingsKeys.LEAD_DAYS_RANGE))

    var dailyLogReminder: Boolean
        get() = bool(SettingsKeys.DAILY_LOG_REMINDER, true)
        set(value) = putBool(SettingsKeys.DAILY_LOG_REMINDER, value)

    var dailyLogMinutes: Int
        get() = SettingsKeys.clampedDailyLogMinutes(int(SettingsKeys.DAILY_LOG_TIME) ?: SettingsKeys.DEFAULT_DAILY_LOG_MINUTES)
        set(value) = putInt(SettingsKeys.DAILY_LOG_TIME, SettingsKeys.clampedDailyLogMinutes(value))

    var biometricLockEnabled: Boolean
        get() = bool(SettingsKeys.BIOMETRIC_LOCK_ENABLED, false)
        set(value) = putBool(SettingsKeys.BIOMETRIC_LOCK_ENABLED, value)

    fun observe(onChange: (String?) -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> onChange(key) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
}

@Composable
fun rememberSettingsPreferences(): SettingsPreferences {
    val context = LocalContext.current
    return remember(context) { SettingsPreferences(context) }
}

/** `@AppStorage(key) var x = default` para un Boolean: estado que sigue a la preferencia. */
class BoolPreference internal constructor(private val state: MutableState<Boolean>, private val write: (Boolean) -> Unit) {
    var value: Boolean
        get() = state.value
        set(v) {
            state.value = v
            write(v)
        }
}

@Composable
fun rememberBoolPreference(key: String, default: Boolean): BoolPreference {
    val prefs = rememberSettingsPreferences()
    val state = remember(key) { mutableStateOf(prefs.bool(key, default)) }
    DisposableEffect(key) {
        val stop = prefs.observe { changed -> if (changed == key) state.value = prefs.bool(key, default) }
        onDispose(stop)
    }
    return remember(state) { BoolPreference(state) { prefs.putBool(key, it) } }
}
