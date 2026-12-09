package app.monavi.system.reminders

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant

// Lo que en iOS es un `UNNotificationRequest` con su `UNMutableNotificationContent` y su
// disparador (`UNCalendarNotificationTrigger` / `UNTimeIntervalNotificationTrigger`). En Android
// se guarda tal cual (JSON) para volver a programarlo con AlarmManager después de reiniciar el
// teléfono o de actualizar la app. Sin clases de Android: lo usan las pruebas de JVM.

/** Un aviso local ya armado: identificador estable, textos (ya traducidos), cuándo y a dónde lleva. */
@Serializable
data class PlannedReminder(
    /** Identificador estable por registro, como iOS: "bill-lead-<id>", "card-due-<id>"... */
    val id: String,
    val title: String,
    val body: String,
    /** Cuándo debe sonar (milisegundos desde 1970, UTC). */
    val fireAtEpochMillis: Long,
    /** `interruptionLevel = .timeSensitive` de iOS: el día de pago o un pago vencido. */
    val timeSensitive: Boolean = false,
    /** `categoryIdentifier` de iOS: decide qué botones lleva el aviso. */
    val category: String? = null,
    /** `userInfo` de iOS (solo texto): "screen", "debtId", "recurringId"... */
    val userInfo: Map<String, String> = emptyMap(),
    /** `threadIdentifier` de iOS. */
    val thread: String = THREAD_REMINDERS,
) {
    val fireAt: Instant get() = Instant.ofEpochMilli(fireAtEpochMillis)

    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        const val THREAD_REMINDERS = "monavi-recordatorios"
        const val THREAD_RECEIPTS = "monavi-facturas"

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

        fun fromJson(text: String?): PlannedReminder? =
            text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }

        fun at(
            id: String,
            title: String,
            body: String,
            fireAt: Instant,
            timeSensitive: Boolean = false,
            category: String? = null,
            userInfo: Map<String, String> = emptyMap(),
            thread: String = THREAD_REMINDERS,
        ) = PlannedReminder(id, title, body, fireAt.toEpochMilli(), timeSensitive, category, userInfo, thread)
    }
}

/**
 * Lo que hace cada `schedule...` de iOS: primero borra los avisos pendientes que cumplen
 * [shouldCancel] (los de ese tipo, viejos o de registros que ya no existen) y después programa
 * [schedule]. Así nunca quedan duplicados ni avisos de algo que ya se borró o se pagó.
 */
class ReminderPlan(
    val schedule: List<PlannedReminder>,
    val shouldCancel: (String) -> Boolean,
) {
    val ids: List<String> get() = schedule.map { it.id }
}
