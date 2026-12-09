package app.monavi.features.dashboard

import android.content.Context
import android.content.SharedPreferences
import app.monavi.core.KeyValueStore
import app.monavi.core.MonAviStores
import app.monavi.data.model.BudgetProgress
import app.monavi.system.widgets.MonAviWidgets

/**
 * `UserDefaults.standard` de iOS sobre el archivo único de SharedPreferences "monavi"
 * (mismas claves que iOS). Lee también lo que Ajustes guarda como booleano/entero nativo.
 */
class SharedPreferencesKeyValueStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun getString(key: String): String? = prefs.all[key]?.toString()

    override fun putString(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }

    override fun getBoolean(key: String): Boolean? = when (val v = prefs.all[key]) {
        is Boolean -> v
        is String -> v == "true"
        is Int -> v != 0
        else -> null
    }

    override fun putBoolean(key: String, value: Boolean?) {
        prefs.edit().apply { if (value == null) remove(key) else putBoolean(key, value) }.apply()
    }

    override fun keys(): Set<String> = prefs.all.keys
}

/**
 * Conecta `MonAviStores` (InMemory por defecto) al archivo "monavi". Lo llama `MonAviApp.onCreate`
 * (y Hoy al aparecer, para las pruebas). Idempotente.
 */
object DashboardStores {
    const val PREFS_FILE = "monavi"
    @Volatile private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val store = SharedPreferencesKeyValueStore(context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE))
            MonAviStores.standard = store
            MonAviStores.shared = store
            installed = true
        }
    }
}

/** Claves de `UserDefaults` que usa Hoy (iguales a iOS). */
object DashboardKeys {
    const val DEBT_ALERT_DISMISSED_TITLE = "monavi.debtAlertDismissedTitle"
    const val DEBT_ALERT_DISMISSED_AT = "monavi.debtAlertDismissedAt"
    const val HEALTH_LEVEL_DISMISSED_AT = "monavi.healthLevelDismissedAt"
    const val PRIMARY_PROMPT_DISMISSED = "monavi.primaryPromptDismissed"
    const val GUARD_DISMISSED = "monavi.guardDismissed"
    const val HIDE_WELCOME_MISSION = "monavi.hideWelcomeMissionInHoy"
    const val HIDE_SAVINGS_CARD = "monavi.hideSavingsCardInHoy"
    const val HIDE_BUDGET_INVITE = "monavi.hideBudgetInviteInHoy"
    const val FIRST_INVOICE_OFFERED = "monavi.firstInvoiceOffered"
    const val REVIEW_MOMENTS = "monavi.review.moments"
    const val ASK_INVOICE_AFTER_EXPENSE = "monavi.askInvoiceAfterExpense"
    const val ADVANCED_MODE = "isAdvancedMode"

    fun closedDays(userId: String) = "monavi.closedDays.${userId.uppercase()}"
    fun recurringSuggestionsDismissed(userId: String) = "monavi.recurringSuggestions.dismissed.${userId.uppercase()}"
    fun celebratedBudgetMonth(year: Int, month: Int) = "monavi.celebrated.budgetMonth.$year-$month"
}

/** `DayWidgetUpdater.refresh(userId:)` y el snapshot de presupuestos (widgets de Glance). */
object WidgetRefresher {
    /** Vuelve a armar el widget "Tu día" con los movimientos del mes. */
    fun refresh() = MonAviWidgets.refreshDay()

    /** Los presupuestos que cargó Hoy (iOS: `budgetsViewModel.refresh` publica el snapshot). */
    fun publishBudgets(progresses: List<BudgetProgress>) = MonAviWidgets.publishBudgets(progresses)
}

/** Notificaciones locales de iOS (recordatorios del día, tarjetas): en Android no hacen nada aún. */
interface ReminderScheduler {
    fun scheduleDailyReminders() = Unit
    fun refreshCardReminders() = Unit

    object NoOp : ReminderScheduler
}
