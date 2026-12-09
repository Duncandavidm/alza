package app.monavi.system.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationManagerCompat
import app.monavi.data.SharedPreferencesKeyValueStore
import java.time.Instant

/**
 * [ReminderEngine] de Android: cada aviso es una alarma de AlarmManager **inexacta**
 * (`setAndAllowWhileIdle`, sin el permiso SCHEDULE_EXACT_ALARM): puede llegar unos minutos
 * después de la hora, pero suena aunque el teléfono esté en reposo. Lo programado se guarda en
 * [ReminderStore] (SharedPreferences propias) para poder listarlo, borrarlo por prefijo y volver a
 * programarlo después de reiniciar el teléfono o de actualizar la app ([ReminderBootReceiver]).
 */
class AlarmReminderEngine(context: Context, private val clock: () -> Instant = Instant::now) : ReminderEngine {
    private val app = context.applicationContext
    val store = ReminderStore(SharedPreferencesKeyValueStore(app.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)))
    private val alarms: AlarmManager? get() = app.getSystemService(AlarmManager::class.java)

    override fun schedule(reminder: PlannedReminder) {
        store.put(reminder)
        arm(reminder)
    }

    override fun cancel(ids: Collection<String>, delivered: Boolean) {
        if (ids.isEmpty()) return
        store.remove(ids)
        ids.forEach { id -> runCatching { alarms?.cancel(fireIntent(id)) } }
        if (delivered) ReminderNotifier.cancelDelivered(app, ids)
    }

    override fun pending(): List<PlannedReminder> = store.all()

    override fun deliverNow(reminder: PlannedReminder) = ReminderNotifier.post(app, reminder)

    override fun removeAll() {
        store.all().forEach { runCatching { alarms?.cancel(fireIntent(it.id)) } }
        store.clear()
        runCatching { NotificationManagerCompat.from(app).cancelAll() }
    }

    /** Sonó la alarma de [id]: se muestra con lo guardado (si no se borró antes) y deja de estar pendiente. */
    fun fire(id: String) {
        val reminder = store.get(id) ?: return
        store.remove(listOf(id))
        ReminderNotifier.post(app, reminder)
    }

    /** Después de reiniciar o actualizar: AlarmManager olvidó todo, se vuelve a programar lo guardado. */
    fun rearmAll() {
        val plan = store.planRearm(clock())
        plan.reschedule.forEach(::arm)
        store.remove((plan.deliverNow + plan.drop).map { it.id })
        plan.deliverNow.forEach { ReminderNotifier.post(app, it) }
    }

    private fun arm(reminder: PlannedReminder) {
        val at = maxOf(reminder.fireAtEpochMillis, clock().toEpochMilli() + 1_000)
        runCatching { alarms?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fireIntent(reminder.id)) }
    }

    /** Un PendingIntent distinto por aviso (el id va en la URI, así `filterEquals` los separa). */
    private fun fireIntent(id: String): PendingIntent {
        val intent = Intent(app, ReminderAlarmReceiver::class.java)
            .setAction(ReminderAlarmReceiver.ACTION_FIRE)
            .setData(Uri.Builder().scheme("monavi-reminder").authority("fire").appendPath(id).build())
        return PendingIntent.getBroadcast(app, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        /** Archivo aparte de "monavi": la lista cambia seguido y no debe despertar a quien escucha Ajustes. */
        const val PREFS_FILE = "monavi-reminders"
    }
}
