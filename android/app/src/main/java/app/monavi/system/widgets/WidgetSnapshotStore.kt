package app.monavi.system.widgets

import android.content.Context
import app.monavi.core.KeyValueStore
import app.monavi.data.SharedPreferencesKeyValueStore
import kotlinx.serialization.json.Json

/**
 * Donde viven los snapshots de los widgets (el App Group `group.app.monavi.shared` de iOS). En
 * Android los widgets corren en el mismo proceso que la app, así que basta un archivo propio de
 * SharedPreferences ([PREFS_FILE]); se guarda como JSON (kotlinx.serialization) con las mismas
 * claves que iOS. Recibe el [KeyValueStore] inyectado para probarlo sin Android.
 */
class WidgetSnapshotStore(private val store: KeyValueStore) {

    fun loadDay(): DayWidgetSnapshot? = decode(store.getString(DAY_KEY))

    fun saveDay(snapshot: DayWidgetSnapshot) = store.putString(DAY_KEY, json.encodeToString(DayWidgetSnapshot.serializer(), snapshot))

    fun loadBudgets(): BudgetWidgetSnapshot? =
        store.getString(BUDGET_KEY)?.let { runCatching { json.decodeFromString(BudgetWidgetSnapshot.serializer(), it) }.getOrNull() }

    fun saveBudgets(snapshot: BudgetWidgetSnapshot) =
        store.putString(BUDGET_KEY, json.encodeToString(BudgetWidgetSnapshot.serializer(), snapshot))

    /** El ojo del widget "Tu día": oculta los montos (por privacidad). */
    var hideAmounts: Boolean
        get() = store.getBoolean(HIDE_AMOUNTS_KEY) ?: false
        set(value) = store.putBoolean(HIDE_AMOUNTS_KEY, value)

    /** Al cerrar sesión o empezar de cero: los widgets no siguen mostrando la cuenta anterior. */
    fun clear() {
        store.remove(DAY_KEY)
        store.remove(HIDE_AMOUNTS_KEY)
        store.remove(BUDGET_KEY)
    }

    private fun decode(text: String?): DayWidgetSnapshot? =
        text?.let { runCatching { json.decodeFromString(DayWidgetSnapshot.serializer(), it) }.getOrNull() }

    companion object {
        const val PREFS_FILE = "monavi_widgets"
        const val DAY_KEY = "day_widget_snapshot_v1"
        const val HIDE_AMOUNTS_KEY = "day_widget_hide_amounts"
        const val BUDGET_KEY = "budget_widget_snapshot_v1"

        /** Campos nuevos o viejos no rompen la lectura entre versiones de la app. */
        val json = Json { ignoreUnknownKeys = true }

        fun from(context: Context): WidgetSnapshotStore =
            WidgetSnapshotStore(
                SharedPreferencesKeyValueStore(context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)),
            )
    }
}
