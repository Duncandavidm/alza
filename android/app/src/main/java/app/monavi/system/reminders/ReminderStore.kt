package app.monavi.system.reminders

import app.monavi.core.KeyValueStore
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant

/**
 * Los avisos pendientes guardados en el teléfono. iOS los guarda solo
 * (`getPendingNotificationRequests`); AlarmManager no deja listarlos ni sobrevive a un reinicio,
 * así que aquí se guardan para poder borrarlos por prefijo y volver a programarlos después de
 * reiniciar o actualizar la app. Una sola clave con la lista en JSON.
 */
class ReminderStore(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val listSerializer = ListSerializer(PlannedReminder.serializer())
    private val lock = Any()

    fun all(): List<PlannedReminder> = synchronized(lock) { read() }

    fun get(id: String): PlannedReminder? = all().firstOrNull { it.id == id }

    fun put(reminder: PlannedReminder) = synchronized(lock) {
        write(read().filterNot { it.id == reminder.id } + reminder)
    }

    fun remove(ids: Collection<String>) = synchronized(lock) {
        if (ids.isEmpty()) return@synchronized
        val set = ids.toSet()
        write(read().filterNot { it.id in set })
    }

    fun clear() = synchronized(lock) { store.remove(KEY) }

    /**
     * Qué hacer con lo guardado al reiniciar el teléfono: lo que sigue en el futuro se vuelve a
     * programar; lo que debía sonar mientras estaba apagado sale ya si pasó hace poco
     * ([grace]); lo más viejo se descarta. El recordatorio diario viejo nunca sale tarde.
     */
    fun planRearm(now: Instant, grace: Duration = REARM_GRACE): RearmPlan {
        val all = all()
        val future = all.filter { it.fireAt > now }
        val missed = all.filter {
            it.fireAt <= now && Duration.between(it.fireAt, now) <= grace && !it.id.startsWith(ReminderPlanner.DAILY_LOG_PREFIX)
        }
        val dropped = all.filter { it !in future && it !in missed }
        return RearmPlan(future, missed, dropped)
    }

    data class RearmPlan(
        val reschedule: List<PlannedReminder>,
        val deliverNow: List<PlannedReminder>,
        val drop: List<PlannedReminder>,
    )

    private fun read(): List<PlannedReminder> =
        store.getString(KEY)?.let { runCatching { json.decodeFromString(listSerializer, it) }.getOrNull() }.orEmpty()

    private fun write(list: List<PlannedReminder>) {
        if (list.isEmpty()) store.remove(KEY) else store.putString(KEY, json.encodeToString(listSerializer, list))
    }

    companion object {
        const val KEY = "monavi.android.scheduledReminders"
        val REARM_GRACE: Duration = Duration.ofHours(1)
    }
}
