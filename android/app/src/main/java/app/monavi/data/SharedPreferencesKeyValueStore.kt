package app.monavi.data

import android.content.Context
import android.content.SharedPreferences
import app.monavi.core.KeyValueStore

/**
 * `UserDefaults.standard` de iOS para la lógica de core (`MonAviStores.standard`): las
 * SharedPreferences `"monavi"`, el mismo archivo que usan Ajustes y el bloqueo.
 *
 * Se lee con `toString()` para aceptar también lo que otras pantallas guardan con su tipo
 * nativo (Boolean/Int de `SettingsPreferences`): `true` → "true". Se escribe como texto.
 */
class SharedPreferencesKeyValueStore(private val prefs: SharedPreferences) : KeyValueStore {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE))

    override fun getString(key: String): String? = prefs.all[key]?.toString()

    override fun putString(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }

    override fun keys(): Set<String> = prefs.all.keys

    companion object {
        const val PREFS_FILE = "monavi"
    }
}
