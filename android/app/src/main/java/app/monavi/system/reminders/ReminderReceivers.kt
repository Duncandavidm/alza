package app.monavi.system.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Sonó la alarma de un aviso ([ACTION_FIRE]) o se tocó un botón del aviso ([ACTION_RESPOND]:
 * "Sí, ya lo pagué", "Recordarme más tarde"...). Los botones se resuelven en segundo plano, sin
 * abrir la app, como `NotificationPresenter.userNotificationCenter(_:didReceive:)` de iOS.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_FIRE -> {
                val id = intent.data?.lastPathSegment ?: return
                runCatching { ReminderSystem.engine(context).fire(id) }
            }
            ACTION_RESPOND -> {
                val action = intent.getStringExtra(ReminderNotifier.EXTRA_ACTION) ?: return
                val reminder = PlannedReminder.fromJson(intent.getStringExtra(ReminderNotifier.EXTRA_REMINDER_JSON)) ?: return
                val typed = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(ReminderNotifier.KEY_TYPED_TEXT)?.toString().orEmpty()
                val app = context.applicationContext
                // El aviso respondido se quita de la barra (iOS lo hace solo).
                ReminderNotifier.cancelDelivered(app, listOf(reminder.id))
                val pending = goAsync()
                scope.launch {
                    try {
                        // goAsync da ~10 s: lo que tarde más se corta y avisa que falló.
                        withTimeoutOrNull(9_000) { ReminderActions.handle(app, action, reminder, typed) }
                    } catch (_: Throwable) {
                        // Nunca tumbar el proceso por un botón.
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "app.monavi.reminders.FIRE"
        const val ACTION_RESPOND = "app.monavi.reminders.RESPOND"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

/**
 * Al reiniciar el teléfono (BOOT_COMPLETED) o al actualizar la app (MY_PACKAGE_REPLACED)
 * AlarmManager pierde las alarmas: se vuelven a programar desde lo guardado. Al abrir la app,
 * `ReminderScheduler.refreshAll` los vuelve a calcular con datos frescos.
 */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, ACTION_QUICKBOOT ->
                runCatching { ReminderSystem.engine(context).rearmAll() }
        }
    }

    private companion object {
        /** Algunos fabricantes mandan este en vez de BOOT_COMPLETED. */
        const val ACTION_QUICKBOOT = "android.intent.action.QUICKBOOT_POWERON"
    }
}
