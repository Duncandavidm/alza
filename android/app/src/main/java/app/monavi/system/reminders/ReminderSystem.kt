package app.monavi.system.reminders

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import app.monavi.core.notifications.NotificationManager
import app.monavi.core.recurring.RecurringDetector
import app.monavi.data.Backend
import app.monavi.data.SharedPreferencesKeyValueStore
import app.monavi.data.model.Bill
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.BillsRepository
import app.monavi.data.repo.DebtsRepository
import app.monavi.data.repo.RecurringRepository
import app.monavi.data.repo.TransactionsRepository
import app.monavi.features.budgets.GroupCReminders
import app.monavi.features.insights.GroupDHooks
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant

/**
 * Conecta los avisos locales con la app (lo que en iOS hacen `MonAviApp`, `ReminderScheduler`,
 * `DashboardTabView` y `SettingsView`):
 * - instala el motor de alarmas en [Reminders] y en el gancho de las pantallas del grupo C
 *   (cuentas por pagar, pagos fijos, gastos que se repiten);
 * - anotar un movimiento cancela el "¿Anotaste tus gastos de hoy?" de esta noche y borrarlo
 *   cancela su «Escanea la factura»;
 * - vuelve a programar todo ([ReminderRefresher]) al iniciar sesión, al volver a la app y al
 *   cambiar en Ajustes los días de anticipación o el recordatorio diario.
 */
object ReminderSystem {
    @Volatile private var engine: AlarmReminderEngine? = null
    @Volatile private var installed = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** El motor (también desde los receptores, que pueden correr con la app cerrada). */
    fun engine(context: Context): AlarmReminderEngine =
        engine ?: synchronized(this) { engine ?: AlarmReminderEngine(context).also { engine = it } }

    /** Lo llama `MonAviApp.onCreate`, después de conectar `MonAviStores`. Idempotente. */
    fun install(app: Application) {
        if (installed) return
        installed = true
        runCatching { installHooks(app) }
    }

    private fun installHooks(app: Application) {
        Reminders.coordinator = ReminderCoordinator(engine(app))
        Reminders.refreshAllHandler = { userId -> requestRefresh(app, userId, force = true) }

        // Las pantallas del grupo C ya llaman a este gancho (BillsViewModel, RecurringViewModel...).
        GroupCReminders.current = object : GroupCReminders {
            override fun scheduleRecurringReminders(items: List<RecurringTransaction>) = Reminders.scheduleRecurringReminders(items)
            override fun scheduleBillReminders(bills: List<Bill>) = Reminders.scheduleBillReminders(bills)
            override fun scheduleSuggestedRecurring(suggestions: List<RecurringDetector.Suggestion>) = Reminders.scheduleSuggestedRecurring(suggestions)
            override fun sendSurplusAdvice(message: String) = Reminders.sendSurplusAdvice(message)
        }

        // Deudas (DebtsViewModel) ya llama a este gancho al cargar y al cambiar el día de pago.
        GroupDHooks.scheduleCardPayments = { debts -> Reminders.scheduleCardPayments(debts) }

        // TransactionsRepository.add / delete de iOS: ya anotó algo hoy; ese gasto ya no existe.
        val previousOnAdded = TransactionsRepository.onAdded
        TransactionsRepository.onAdded = { created ->
            previousOnAdded?.invoke(created)
            Reminders.scheduleDailyLogReminders(loggedToday = true)
        }
        val previousOnDeleted = TransactionsRepository.onDeleted
        TransactionsRepository.onDeleted = { deleted ->
            previousOnDeleted?.invoke(deleted)
            Reminders.cancelReceiptScanReminder(deleted.id)
        }

        app.registerActivityLifecycleCallbacks(ForegroundTracker(app))
        watchSettings(app)
        watchSession(app)
    }

    // MARK: - Volver a programar todo

    private val refreshMutex = Mutex()
    @Volatile private var lastRefresh: Pair<String, Instant>? = null

    /** Al volver a la app no se recalcula más de una vez por minuto (sí al cambiar Ajustes). */
    private val minInterval: Duration = Duration.ofMinutes(1)

    fun requestRefresh(context: Context, userId: String? = Backend.userId, force: Boolean = false) {
        userId ?: return
        val app = context.applicationContext
        scope.launch {
            refreshMutex.withLock {
                val last = lastRefresh
                if (!force && last != null && last.first == userId && Duration.between(last.second, Instant.now()) < minInterval) return@withLock
                lastRefresh = userId to Instant.now()
                ReminderRefresher.refreshAll(app, userId)
            }
        }
    }

    /** Con la app en primer plano los avisos llegan callados; al volver se reprograma todo. */
    private class ForegroundTracker(private val app: Application) : Application.ActivityLifecycleCallbacks {
        private var started = 0
        private var couldPost: Boolean? = null

        override fun onActivityStarted(activity: Activity) {
            started++
            ReminderNotifier.isAppInForeground = true
            if (started == 1) {
                // Si acaba de dar el permiso (en Ajustes del sistema o en el diálogo), se programa ya.
                val canPost = ReminderNotifier.canPost(app)
                val justAllowed = couldPost == false && canPost
                couldPost = canPost
                requestRefresh(app, force = justAllowed)
            }
        }

        override fun onActivityResumed(activity: Activity) {
            val canPost = ReminderNotifier.canPost(app)
            if (couldPost == false && canPost) requestRefresh(app, force = true)
            couldPost = canPost
        }

        override fun onActivityStopped(activity: Activity) {
            started = (started - 1).coerceAtLeast(0)
            if (started == 0) ReminderNotifier.isAppInForeground = false
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    // MARK: - Ajustes > Notificaciones (`.onChange` de SettingsView)

    private val settingsKeys = setOf(
        NotificationManager.reminderLeadDaysKey,
        NotificationManager.dailyLogReminderKey,
        NotificationManager.dailyLogTimeKey,
    )

    /** SharedPreferences guarda el listener con referencia débil: se queda aquí. */
    private var settingsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var settingsDebounce: Job? = null

    private fun watchSettings(app: Application) {
        val prefs = app.getSharedPreferences(SharedPreferencesKeyValueStore.PREFS_FILE, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key !in settingsKeys) return@OnSharedPreferenceChangeListener
            // El selector de días cambia de a uno: se espera a que se quede quieto.
            settingsDebounce?.cancel()
            settingsDebounce = scope.launch {
                delay(800)
                requestRefresh(app, force = true)
            }
        }
        settingsListener = listener
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    // MARK: - Sesión

    private fun watchSession(app: Application) {
        scope.launch {
            var lastUser: String? = null
            runCatching {
                Backend.client.auth.sessionStatus.collect { status ->
                    if (status is SessionStatus.Authenticated) {
                        val userId = status.session.user?.id
                        // Supabase vuelve a emitir al renovar el token: solo con un usuario nuevo.
                        if (userId != null && userId != lastUser) {
                            lastUser = userId
                            requestRefresh(app, userId, force = true)
                        }
                    } else if (status is SessionStatus.NotAuthenticated) {
                        // Cerró sesión (desde Ajustes o donde sea): no deben llegar avisos de esa cuenta.
                        if (lastUser != null) Reminders.removeAllScheduled()
                        lastUser = null
                    }
                }
            }
        }
    }
}

/**
 * `ReminderScheduler.refreshAll` de iOS: con permiso de notificaciones, vuelve a programar los
 * recordatorios con datos frescos del servidor. Además de lo de iOS (cuentas por pagar, pagos
 * fijos y el recordatorio diario), aquí también van tarjetas, ahorro bloqueado y cuenta en
 * negativo, que iOS solo programa al abrir Hoy: así siguen al día aunque no se abra Hoy.
 */
object ReminderRefresher {
    suspend fun refreshAll(context: Context, userId: String) {
        if (!ReminderNotifier.canPost(context)) return
        runCatching { BillsRepository.fetchAllUnordered(userId) }.onSuccess(Reminders::scheduleBillReminders)
        runCatching { RecurringRepository.fetchAllUnordered(userId) }.onSuccess(Reminders::scheduleRecurringReminders)
        runCatching { TransactionsRepository.fetchToday(userId) }.onSuccess { Reminders.scheduleDailyLogReminders(loggedToday = it.isNotEmpty()) }
        runCatching { DebtsRepository.fetchAllUnordered(userId) }.onSuccess(Reminders::scheduleCardPayments)
        runCatching { AccountsRepository.fetchAllUnordered(userId) }.onSuccess { accounts ->
            Reminders.scheduleSavingsAvailability(accounts)
            Reminders.scheduleNegativeBalanceReminder(ReminderPlanner.negativeAccounts(accounts))
        }
    }
}
