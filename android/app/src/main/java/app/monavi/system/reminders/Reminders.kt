package app.monavi.system.reminders

import app.monavi.core.KeyValueStore
import app.monavi.core.MonAviCalendar
import app.monavi.core.MonAviStores
import app.monavi.core.i18n.tr
import app.monavi.core.notifications.NotificationManager
import app.monavi.core.recurring.RecurringDetector
import app.monavi.data.model.Account
import app.monavi.data.model.Bill
import app.monavi.data.model.Debt
import app.monavi.data.model.RecurringTransaction
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

// Las funciones `NotificationManager.schedule...` / `remove...` / `send...` de iOS, sin clases de
// Android: la programación real la hace un [ReminderEngine] (AlarmManager en la app, uno falso en
// las pruebas). Las pantallas llaman a [Reminders]; sin motor instalado (pruebas, capturas) no
// hace nada.

/** Lo que en iOS hace `UNUserNotificationCenter` con los avisos locales. */
interface ReminderEngine {
    /** Programa (o reemplaza, mismo id) un aviso. */
    fun schedule(reminder: PlannedReminder)

    /** Borra avisos pendientes; con [delivered] también los que ya están en la barra. */
    fun cancel(ids: Collection<String>, delivered: Boolean = false)

    /** Los avisos pendientes (`getPendingNotificationRequests`). */
    fun pending(): List<PlannedReminder>

    /** Un aviso que sale ya (`UNTimeIntervalNotificationTrigger(timeInterval: 1)`). */
    fun deliverNow(reminder: PlannedReminder)

    /** `removeAllPendingNotificationRequests` + `removeAllDeliveredNotifications`. */
    fun removeAll()
}

/** Preferencias de Ajustes (mismas claves que iOS) leídas del almacenamiento compartido. */
class ReminderSettings(private val store: () -> KeyValueStore = { MonAviStores.standard }) {
    private fun int(key: String): Int? = store().getString(key)?.let { it.toIntOrNull() ?: it.toDoubleOrNull()?.toInt() }

    /** NotificationManager.reminderLeadDays: 0 o nada guardado -> 3. */
    val leadDays: Int
        get() = int(NotificationManager.reminderLeadDaysKey)?.takeIf { it > 0 } ?: NotificationManager.defaultLeadDays

    /** NotificationManager.isDailyLogReminderEnabled (por defecto sí). */
    val dailyLogEnabled: Boolean
        get() = store().getString(NotificationManager.dailyLogReminderKey)?.let { it == "true" || it == "1" } ?: true

    val dailyLogMinutes: Int
        get() = NotificationManager.clampedDailyLogMinutes(int(NotificationManager.dailyLogTimeKey) ?: NotificationManager.defaultDailyLogMinutes)
}

/**
 * La lógica de `NotificationManager` de iOS que borra y vuelve a programar cada tipo de aviso,
 * sobre un [ReminderEngine]. Se prueba en JVM con un motor falso.
 */
class ReminderCoordinator(
    val engine: ReminderEngine,
    private val settings: ReminderSettings = ReminderSettings(),
    private val store: () -> KeyValueStore = { MonAviStores.standard },
    private val clock: () -> Instant = Instant::now,
    private val calendar: () -> MonAviCalendar = { MonAviCalendar.current },
) {
    /** Borra lo que el plan reemplaza y programa lo nuevo. */
    fun apply(plan: ReminderPlan) {
        val stale = engine.pending().map { it.id }.filter(plan.shouldCancel)
        if (stale.isNotEmpty()) engine.cancel(stale)
        plan.schedule.forEach(engine::schedule)
    }

    fun scheduleBillReminders(bills: List<Bill>) =
        apply(ReminderPlanner.bills(bills, settings.leadDays, clock(), calendar()))

    fun scheduleRecurringReminders(items: List<RecurringTransaction>) =
        apply(ReminderPlanner.recurring(items, settings.leadDays, clock(), calendar()))

    fun scheduleSavingsAvailability(accounts: List<Account>) =
        apply(ReminderPlanner.savingsAvailability(accounts, clock(), calendar()))

    fun removeSavingsAvailability(accountId: String) = engine.cancel(listOf(NotificationManager.savingsId(accountId)))

    fun scheduleNegativeBalanceReminder(negativeAccounts: List<Account>) =
        apply(ReminderPlanner.negativeBalance(negativeAccounts, clock(), calendar()))

    fun scheduleCardPayments(debts: List<Debt>) =
        apply(ReminderPlanner.cardPayments(debts, clock(), calendar(), store()))

    fun scheduleSuggestedRecurring(suggestions: List<RecurringDetector.Suggestion>) =
        apply(ReminderPlanner.suggestedRecurring(suggestions, clock(), calendar()))

    fun scheduleDailyLogReminders(loggedToday: Boolean) =
        apply(ReminderPlanner.dailyLog(loggedToday, settings.dailyLogEnabled, settings.dailyLogMinutes, clock(), calendar()))

    /** Pago con tarjeta detectado: «Escanea la factura de este pago» (máximo 2 pendientes). */
    fun scheduleReceiptScanReminder(transactionId: String, merchant: String?, amount: BigDecimal, partnerName: String?, paidAt: Instant = clock()) {
        val reminder = ReminderPlanner.receiptScan(transactionId, merchant, amount, partnerName, paidAt, clock(), calendar()) ?: return
        val overflow = ReminderPlanner.receiptScanOverflow(engine.pending(), reminder.id)
        if (overflow.isNotEmpty()) engine.cancel(overflow)
        engine.schedule(reminder)
    }

    /** Ya escaneó la factura de ese gasto (o lo borró): el aviso sobra, también si ya llegó. */
    fun cancelReceiptScanReminder(transactionId: String) =
        engine.cancel(listOf(NotificationManager.receiptScanReminderId(transactionId)), delivered = true)

    /**
     * Pago con tarjeta en un comercio aliado: recuerda escanear la factura. Máximo uno por
     * comercio por día (se guardan los últimos 30 enviados).
     */
    fun sendPartnerCardPaymentHint(merchantName: String, date: Instant = clock()) {
        val id = NotificationManager.partnerCardHintId(merchantName, date, calendar())
        val kv = store()
        val sent = kv.getString(PARTNER_HINT_SENT_KEY)
            ?.let { runCatching { Json.decodeFromString(stringList, it) }.getOrNull() }
            .orEmpty()
        if (id in sent) return
        kv.putString(PARTNER_HINT_SENT_KEY, Json.encodeToString(stringList, (sent + id).takeLast(30)))
        engine.deliverNow(
            PlannedReminder.at(
                id = id,
                title = tr("Pagaste en %@ 💳", merchantName),
                body = tr("Escanea tu factura para ganar tu cashback y el bono por pagar con tarjeta."),
                fireAt = clock(),
                userInfo = mapOf("screen" to "points"),
            ),
        )
    }

    /** Al terminar de pagar todas las cuentas: el consejo de qué hacer con lo que sobró. */
    fun sendSurplusAdvice(message: String) {
        engine.deliverNow(
            PlannedReminder.at(
                id = "surplus-advice-${UUID.randomUUID()}",
                title = tr("Te sobró dinero: qué hacer con él"),
                body = message,
                fireAt = clock(),
            ),
        )
    }

    /** Cuenta nueva, reiniciada o sesión cerrada: nada de lo programado antes debe llegar. */
    fun removeAllScheduled() = engine.removeAll()

    companion object {
        /** NotificationManager.partnerCardHintSentKey (lista de ids ya enviados). */
        const val PARTNER_HINT_SENT_KEY = "partnerCardHintSent"
        private val stringList = ListSerializer(String.serializer())
    }
}

/**
 * Punto de entrada para las pantallas (el `NotificationManager` estático de iOS). La app instala
 * el motor real al arrancar (`ReminderSystem.install`); sin él, todo es un no-op.
 */
object Reminders {
    @Volatile var coordinator: ReminderCoordinator? = null

    /** iOS ReminderScheduler.refreshAll: lo conecta la app (necesita red y sesión). */
    @Volatile var refreshAllHandler: ((userId: String) -> Unit)? = null

    private inline fun run(block: ReminderCoordinator.() -> Unit) {
        val current = coordinator ?: return
        // Un aviso que no se pudo programar nunca debe tumbar la pantalla que lo pidió.
        runCatching { current.block() }
    }

    fun scheduleBillReminders(bills: List<Bill>) = run { scheduleBillReminders(bills) }
    fun scheduleRecurringReminders(items: List<RecurringTransaction>) = run { scheduleRecurringReminders(items) }
    fun scheduleSavingsAvailability(accounts: List<Account>) = run { scheduleSavingsAvailability(accounts) }
    fun removeSavingsAvailability(accountId: String) = run { removeSavingsAvailability(accountId) }
    fun scheduleNegativeBalanceReminder(negativeAccounts: List<Account>) = run { scheduleNegativeBalanceReminder(negativeAccounts) }
    fun scheduleCardPayments(debts: List<Debt>) = run { scheduleCardPayments(debts) }
    fun scheduleSuggestedRecurring(suggestions: List<RecurringDetector.Suggestion>) = run { scheduleSuggestedRecurring(suggestions) }
    fun scheduleDailyLogReminders(loggedToday: Boolean) = run { scheduleDailyLogReminders(loggedToday) }
    fun scheduleReceiptScanReminder(transactionId: String, merchant: String?, amount: BigDecimal, partnerName: String?, paidAt: Instant = Instant.now()) =
        run { scheduleReceiptScanReminder(transactionId, merchant, amount, partnerName, paidAt) }
    fun cancelReceiptScanReminder(transactionId: String) = run { cancelReceiptScanReminder(transactionId) }
    fun sendPartnerCardPaymentHint(merchantName: String) = run { sendPartnerCardPaymentHint(merchantName) }
    fun sendSurplusAdvice(message: String) = run { sendSurplusAdvice(message) }
    fun removeAllScheduled() = run { removeAllScheduled() }

    /** Vuelve a programar todo con datos frescos del servidor (al abrir la app, al cambiar Ajustes). */
    fun refreshAll(userId: String) {
        runCatching { refreshAllHandler?.invoke(userId) }
    }
}
