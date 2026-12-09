package app.monavi.system.reminders

import android.content.Context
import app.monavi.core.MoneyFormat
import app.monavi.core.MonAviCalendar
import app.monavi.core.MonAviStores
import app.monavi.core.RecurringAmountParser
import app.monavi.core.i18n.tr
import app.monavi.core.notifications.NotificationManager
import app.monavi.data.Backend
import app.monavi.data.model.RecurrenceFrequency
import app.monavi.data.model.SavingsAvailability
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.RecurringRepository
import app.monavi.features.recurring.RecurringSuggestionsModel
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.math.BigDecimal
import java.time.Instant

/**
 * Los botones de los avisos, resueltos sin abrir la app (NotificationPresenter de iOS):
 * "Sí, ya lo pagué/recibí", "Pagué otro monto", "Recordarme más tarde", las respuestas de
 * "¿Ya pagaste X este mes?" y "Aún no, pregúntame en una semana". Cada uno termina con un aviso
 * corto ("Listo: registramos..." o "No se pudo registrar").
 */
object ReminderActions {
    /** Callback para que Hoy se recargue si está abierta (`.recurringLoggedFromNotification`). */
    @Volatile var onDataChanged: (() -> Unit)? = null

    suspend fun handle(context: Context, action: String, reminder: PlannedReminder, typedText: String) {
        val engine = ReminderSystem.engine(context)
        when (action) {
            NotificationManager.recurringConfirmAction ->
                confirmRecurring(engine, reminder.userInfo[NotificationManager.recurringIdKey], typedAmount = null)
            NotificationManager.recurringOtherAmountAction ->
                confirmRecurring(engine, reminder.userInfo[NotificationManager.recurringIdKey], typedAmount = typedText)
            NotificationManager.recurringSnoozeAction -> snoozeRecurring(engine, reminder)
            ReminderPlanner.SAVINGS_NOT_YET_ACTION -> snoozeSavings(engine, reminder)
            ReminderPlanner.SUGGESTED_SAME_ACTION,
            ReminderPlanner.SUGGESTED_OTHER_ACTION,
            ReminderPlanner.SUGGESTED_NOT_YET_ACTION,
            ReminderPlanner.SUGGESTED_DISMISS_ACTION -> handleSuggested(engine, action, reminder.userInfo, typedText)
        }
    }

    /** La sesión de Supabase se lee del disco al crear el cliente: se espera a que termine. */
    private suspend fun awaitUserId(): String? {
        withTimeoutOrNull(5_000) { Backend.client.auth.sessionStatus.first { it !is SessionStatus.Initializing } }
        return Backend.userId
    }

    private fun immediate(engine: ReminderEngine, id: String, title: String, body: String, userInfo: Map<String, String> = emptyMap()) =
        engine.deliverNow(PlannedReminder.at(id = id, title = title, body = body, fireAt = Instant.now(), userInfo = userInfo))

    private fun money(amount: BigDecimal) = MoneyFormat.appCurrency(amount)

    /** "Recordarme más tarde": el mismo aviso (con sus botones) en 2 horas. */
    fun snoozeRecurring(engine: ReminderEngine, reminder: PlannedReminder, now: Instant = Instant.now()) {
        val id = reminder.userInfo[NotificationManager.recurringIdKey] ?: return
        engine.schedule(
            reminder.copy(
                id = NotificationManager.recurringSnoozeId(id),
                fireAtEpochMillis = now.plusSeconds(NotificationManager.recurringSnoozeIntervalSeconds).toEpochMilli(),
            ),
        )
    }

    /** "Sí, ya lo pagué/recibí": registra el movimiento igual que el botón de Hoy. */
    private suspend fun confirmRecurring(engine: ReminderEngine, idString: String?, typedAmount: String?) {
        idString ?: return
        try {
            val userId = awaitUserId() ?: error("Sin sesión")
            val item = RecurringRepository.fetchItem(idString.lowercase())
            engine.cancel(listOf(NotificationManager.recurringSnoozeId(idString), ReminderPlanner.recurringDueId(idString)))

            val calendar = MonAviCalendar.current
            val last = item.lastLoggedOn
            if (last != null && ReminderPlanner.isSamePeriod(last, Instant.now(), item.loggingGranularity, calendar)) {
                val period = when (item.frequency) {
                    RecurrenceFrequency.MONTHLY -> tr("este mes")
                    RecurrenceFrequency.WEEKLY -> tr("esta semana")
                    RecurrenceFrequency.DAILY -> tr("hoy")
                }
                immediate(engine, "recurring-done-$idString", tr("Ya estaba registrado"), tr("%@ ya está anotado %@ en MonAvi.", item.name, period))
                return
            }

            var amount: BigDecimal? = null
            if (typedAmount != null) {
                amount = RecurringAmountParser.parse(typedAmount) ?: run {
                    immediate(
                        engine, "recurring-failed-$idString", tr("No entendimos el monto"),
                        tr("Escribe solo el número, por ejemplo 52.30. Abre MonAvi para registrar %@.", item.name),
                        mapOf("screen" to "home"),
                    )
                    return
                }
            }
            RecurringRepository.logPayment(item, userId, amount)
            immediate(engine, "recurring-done-$idString", tr("Listo"), tr("Listo: registramos %@ por %@.", item.name, money(amount ?: item.amount)))
            onDataChanged?.invoke()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Throwable) {
            immediate(
                engine, "recurring-failed-$idString", tr("No se pudo registrar"),
                tr("Abre MonAvi para registrar este pago fijo. Revisa tu conexión a internet."),
                mapOf("screen" to "home"),
            )
        }
    }

    /** "Aún no": se vuelve a preguntar en una semana (se mueve la fecha de la cuenta). */
    private suspend fun snoozeSavings(engine: ReminderEngine, reminder: PlannedReminder) {
        val accountId = reminder.userInfo["accountId"] ?: return
        val nextWeek = MonAviCalendar.current.localDate(Instant.now()).plusDays(7)
        try {
            awaitUserId() ?: error("Sin sesión")
            AccountsRepository.setAvailableOn(nextWeek, accountId.lowercase())
            val label = SavingsAvailability.label(SavingsAvailability.string(nextWeek)) ?: tr("la próxima semana")
            immediate(engine, "savings-snoozed-$accountId", tr("Te preguntamos en una semana"), tr("Cambiamos la fecha a %@. Puedes cambiarla en Ajustes > Cuentas.", label))
            onDataChanged?.invoke()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Throwable) {
            immediate(
                engine, "savings-snoozed-$accountId", tr("No se pudo cambiar la fecha"),
                tr("Abre MonAvi para cambiar cuándo estará disponible tu dinero."),
                mapOf("screen" to "home"),
            )
        }
    }

    /** Respuesta a "¿Ya pagaste X este mes?" (handleSuggestedRecurring de iOS). */
    private suspend fun handleSuggested(engine: ReminderEngine, action: String, userInfo: Map<String, String>, typedText: String) {
        val key = userInfo["suggestionKey"] ?: return
        val name = userInfo["name"] ?: return
        val baseAmount = userInfo["amount"]?.toBigDecimalOrNull() ?: return
        val day = userInfo["day"]?.toIntOrNull() ?: return
        val accountId = userInfo["accountId"] ?: return
        val category = userInfo["category"]?.takeIf { it.isNotEmpty() }
        engine.cancel(listOf(NotificationManager.suggestedId(key)))
        try {
            val userId = awaitUserId() ?: error("Sin sesión")
            when (action) {
                ReminderPlanner.SUGGESTED_DISMISS_ACTION -> {
                    RecurringSuggestionsModel.markDismissed(MonAviStores.standard, key, userId)
                    return
                }
                ReminderPlanner.SUGGESTED_NOT_YET_ACTION -> {
                    RecurringRepository.saveSuggestion(name, baseAmount, day, accountId, category, userId, logPayment = false)
                    immediate(
                        engine, "suggested-done-$key", tr("Guardado como gasto fijo"),
                        tr("Te recordaremos %@ el día %@ de cada mes. Cuando lo pagues, regístralo con un toque.", name, day.toString()),
                    )
                }
                else -> {
                    var paid = baseAmount
                    if (action == ReminderPlanner.SUGGESTED_OTHER_ACTION) {
                        paid = RecurringAmountParser.parse(typedText) ?: run {
                            immediate(
                                engine, "suggested-failed-$key", tr("No entendimos el monto"),
                                tr("Escribe solo el número, por ejemplo 52.30. Abre MonAvi para registrar %@.", name),
                                mapOf("screen" to "home"),
                            )
                            return
                        }
                    }
                    RecurringRepository.saveSuggestion(name, paid, day, accountId, category, userId, logPayment = true)
                    immediate(
                        engine, "suggested-done-$key", tr("Listo"),
                        tr("Registramos %@ por %@ y lo guardamos como gasto fijo: te lo recordaremos cada mes.", name, money(paid)),
                    )
                }
            }
            onDataChanged?.invoke()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Throwable) {
            immediate(
                engine, "suggested-failed-$key", tr("No se pudo registrar"),
                tr("Abre MonAvi para registrar %@. Revisa tu conexión a internet.", name),
                mapOf("screen" to "home"),
            )
        }
    }
}
