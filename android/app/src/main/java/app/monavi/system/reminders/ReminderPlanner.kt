package app.monavi.system.reminders

import app.monavi.core.AppCountry
import app.monavi.core.CardPaymentTracker
import app.monavi.core.CreditCardSchedule
import app.monavi.core.KeyValueStore
import app.monavi.core.MonAviCalendar
import app.monavi.core.MonAviStores
import app.monavi.core.MoneyFormat
import app.monavi.core.SpanishDates
import app.monavi.core.i18n.tr
import app.monavi.core.notifications.NotificationManager
import app.monavi.core.recurring.RecurringDetector
import app.monavi.data.model.Account
import app.monavi.data.model.Bill
import app.monavi.data.model.BillPriority
import app.monavi.data.model.BillStatus
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.LoggingGranularity
import app.monavi.data.model.RecurrenceFrequency
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.model.SavingsAvailability
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

// Port de la parte de MonAvi/Core/NotificationManager.swift que decide QUÉ avisos programar,
// CUÁNDO y con qué identificador (scheduleBillReminders, scheduleRecurringReminders,
// scheduleSavingsAvailability, scheduleNegativeBalanceReminder, scheduleCardPayments,
// scheduleSuggestedRecurring, scheduleDailyLogReminders, scheduleReceiptScanReminder).
// Lógica pura: el reloj, el calendario y el almacenamiento llegan como parámetros. Los textos
// son los mismos de iOS (misma llave en español) y pasan por `tr`.

object ReminderPlanner {
    // MARK: - Identificadores (mismos prefijos de iOS; los UUID en mayúsculas, como uuidString)

    private fun uid(id: String): String = id.uppercase(Locale.ROOT)

    fun billLeadId(id: String) = "bill-lead-${uid(id)}"
    fun billOverdueId(id: String) = "bill-overdue-${uid(id)}"
    fun billLateId(id: String) = "bill-late-${uid(id)}"
    fun recurringLeadId(id: String) = "recurring-${uid(id)}"
    fun recurringDueId(id: String) = "recurring-due-${uid(id)}"
    fun cardBeforeId(id: String) = "card-before-${uid(id)}"
    fun cardDueId(id: String) = "card-due-${uid(id)}"
    fun cardStatementId(id: String) = "card-statement-${uid(id)}"
    fun dailyLogId(offset: Int) = "daily-log-$offset"

    val billPrefixes = listOf("bill-lead-", "bill-overdue-", "bill-late-")
    val cardPrefixes = listOf("card-before-", "card-due-", "card-statement-")
    const val SAVINGS_PREFIX = "savings-available-"
    const val SUGGESTED_PREFIX = "suggested-recurring-"
    const val SNOOZE_PREFIX = "recurring-snooze-"
    const val DAILY_LOG_PREFIX = "daily-log-"

    /** El aviso de "Recordarme más tarde" de un pago fijo. */
    fun isRecurringSnooze(id: String) = id.startsWith(SNOOZE_PREFIX)

    /** "recurring-<id>" o "recurring-due-<id>" (no el de "Recordarme más tarde"). */
    fun isRecurringReminder(id: String) = id.startsWith("recurring-") && !isRecurringSnooze(id)

    // MARK: - Helpers

    /** `atReminderHour` de iOS: ese día a las 9:00 (hora local). */
    fun atReminderHour(day: LocalDate, calendar: MonAviCalendar): Instant = calendar.startOfDay(day).let {
        calendar.zoned(it).withHour(9).withMinute(0).withSecond(0).withNano(0).toInstant()
    }

    fun atReminderHour(instant: Instant, calendar: MonAviCalendar): Instant = atReminderHour(calendar.localDate(instant), calendar)

    /**
     * Día de vencimiento de una cuenta por pagar: el día que dice la columna ("2026-12-10" = el 10).
     *
     * Diferencia con iOS: iOS lee el texto como medianoche UTC y le pone las 9:00 en la hora
     * local, así que en Panamá (UTC-5) los avisos salían un día antes ("Cuenta vence hoy" el 9).
     * Aquí se usa el día del calendario tal como lo eligió la persona.
     */
    fun billDueDay(bill: Bill, now: Instant, calendar: MonAviCalendar): LocalDate =
        runCatching { LocalDate.parse(bill.dueDate.take(10)) }.getOrNull() ?: calendar.localDate(now)

    private fun money(amount: BigDecimal): String = MoneyFormat.appCurrency(amount)

    private fun days(n: Int): Pair<String, String> = n.toString() to (if (n == 1) "" else "s")

    // MARK: - Cuentas por pagar

    /** Hasta [NotificationManager.maxBills] cuentas pendientes: antes, el día y al día siguiente (9:00). */
    fun bills(
        bills: List<Bill>,
        leadDays: Int,
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
    ): ReminderPlan {
        val today = calendar.localDate(now)
        // Incluye las que vencieron ayer: todavía les toca el aviso de "venció ayer".
        val yesterday = today.minusDays(1)
        val pending = bills
            .map { it to billDueDay(it, now, calendar) }
            .filter { (bill, due) -> bill.status == BillStatus.PENDIENTE && !due.isBefore(yesterday) }
            .sortedBy { it.second }
            .take(NotificationManager.maxBills)

        val out = mutableListOf<PlannedReminder>()
        for ((bill, due) in pending) {
            val amountText = money(bill.amount)
            val urgency = if (bill.priority == BillPriority.CRITICA || bill.priority == BillPriority.ALTA) {
                tr(" — prioridad %@", tr(bill.priority.displayName).lowercase())
            } else {
                ""
            }
            val leadDay = due.minusDays(leadDays.toLong())
            // Como iOS: el aviso de antes solo si ese día (a medianoche) todavía no llega.
            if (calendar.startOfDay(leadDay) > now) {
                val (n, s) = days(leadDays)
                out += PlannedReminder.at(
                    id = billLeadId(bill.id),
                    title = tr("Cuenta por vencer"),
                    body = tr("Recuerda tu pago de %@ por %@ — vence en %@ día%@%@.", bill.name, amountText, n, s, urgency),
                    fireAt = atReminderHour(leadDay, calendar),
                )
            }
            val dueAt = atReminderHour(due, calendar)
            if (dueAt > now) {
                out += PlannedReminder.at(
                    id = billOverdueId(bill.id),
                    title = tr("Cuenta vence hoy"),
                    body = tr("%@ por %@ vence hoy. Cuando la pagues, márcala como pagada en MonAvi.", bill.name, amountText),
                    fireAt = dueAt,
                    timeSensitive = true,
                )
            }
            // Si se marca como pagada antes, el siguiente refresco lo cancela.
            val lateAt = atReminderHour(due.plusDays(1), calendar)
            if (lateAt > now) {
                out += PlannedReminder.at(
                    id = billLateId(bill.id),
                    title = tr("Cuenta vencida"),
                    body = tr("%@ por %@ venció ayer y sigue pendiente. ¿Ya la pagaste? Regístralo en MonAvi.", bill.name, amountText),
                    fireAt = lateAt,
                    timeSensitive = true,
                )
            }
        }
        return ReminderPlan(out) { id -> billPrefixes.any { id.startsWith(it) } }
    }

    // MARK: - Pagos fijos (día fijo del mes o de la semana)

    /** Próxima fecha que le toca a un pago fijo (diarios no llevan aviso). */
    fun recurringDueDate(item: RecurringTransaction, now: Instant, calendar: MonAviCalendar): Instant? = when (item.frequency) {
        RecurrenceFrequency.WEEKLY -> NotificationManager.nextOccurrenceOfWeekday(item.weekday ?: 2, now, calendar)
        RecurrenceFrequency.MONTHLY, RecurrenceFrequency.DAILY -> NotificationManager.nextOccurrenceOfDay(item.dayOfMonth, now, calendar)
    }

    fun isSamePeriod(a: Instant, b: Instant, granularity: LoggingGranularity, calendar: MonAviCalendar): Boolean = when (granularity) {
        LoggingGranularity.MONTH -> calendar.isSameMonth(a, b)
        LoggingGranularity.WEEK_OF_YEAR -> calendar.isSameWeek(a, b)
        LoggingGranularity.DAY -> calendar.isSameDay(a, b)
    }

    /**
     * Por cada pago fijo activo (no diario) que todavía no se registró en su período: un aviso
     * [leadDays] antes (solo gastos) y otro el mismo día con botones ("Sí, ya lo pagué"...).
     * Un "Recordarme más tarde" sigue vivo mientras el pago siga pendiente.
     */
    fun recurring(
        items: List<RecurringTransaction>,
        leadDays: Int,
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
    ): ReminderPlan {
        val candidates = items
            .filter { it.active && it.frequency != RecurrenceFrequency.DAILY }
            .mapNotNull { item ->
                val due = recurringDueDate(item, now, calendar) ?: return@mapNotNull null
                val last = item.lastLoggedOn
                if (last != null && isSamePeriod(last, due, item.loggingGranularity, calendar)) return@mapNotNull null
                item to due
            }
            .sortedBy { it.second }
            .take(NotificationManager.maxRecurring)

        val pendingSnoozes = candidates.map { NotificationManager.recurringSnoozeId(it.first.id) }.toSet()
        val out = mutableListOf<PlannedReminder>()
        for ((item, due) in candidates) {
            val amountText = money(item.amount)
            val isIncome = item.movementType.isInflow
            val leadAt = atReminderHour(calendar.addDays(due, -leadDays), calendar)
            if (!isIncome && leadAt > now) {
                val (n, s) = days(leadDays)
                out += PlannedReminder.at(
                    id = recurringLeadId(item.id),
                    title = tr("Pago fijo por vencer"),
                    body = tr("Recuerda tu pago de %@ por %@ — vence en %@ día%@.", item.name, amountText, n, s),
                    fireAt = leadAt,
                )
            }
            val dueAt = atReminderHour(due, calendar)
            if (dueAt > now) {
                out += PlannedReminder.at(
                    id = recurringDueId(item.id),
                    title = if (isIncome) tr("¿Ya recibiste %@?", item.name) else tr("Hoy toca pagar %@", item.name),
                    body = if (isIncome) {
                        tr("Hoy es el día de %@ (%@). ¿Ya lo recibiste? Mantén presionado para registrarlo.", item.name, amountText)
                    } else {
                        tr("%@, normalmente %@. ¿Ya lo pagaste? Mantén presionado para registrarlo; si fue otro monto, elige «Pagué otro monto».", item.name, amountText)
                    },
                    fireAt = dueAt,
                    timeSensitive = !isIncome,
                    category = if (isIncome) NotificationManager.recurringIncomeCategory else NotificationManager.recurringExpenseCategory,
                    userInfo = mapOf(NotificationManager.recurringIdKey to uid(item.id)),
                )
            }
        }
        return ReminderPlan(out) { id ->
            isRecurringReminder(id) || (isRecurringSnooze(id) && id !in pendingSnoozes)
        }
    }

    // MARK: - Ahorro bloqueado que se libera

    /** El día que el dinero queda libre (9:00): "¿Ya está disponible tu dinero de Ahorros?". */
    fun savingsAvailability(
        accounts: List<Account>,
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
    ): ReminderPlan {
        val upcoming = accounts.mapNotNull { account ->
            if (account.balance.signum() <= 0) return@mapNotNull null
            val day = SavingsAvailability.date(account.availableOn) ?: return@mapNotNull null
            val at = atReminderHour(day, calendar)
            if (at > now) account to at else null
        }
            .sortedBy { it.second }
            .take(NotificationManager.maxSavingsAvailability)

        val out = upcoming.map { (account, at) ->
            PlannedReminder.at(
                id = NotificationManager.savingsId(account.id),
                title = tr("¿Ya está disponible tu dinero de %@?", account.name),
                body = tr("Hoy es la fecha que marcaste para %@ (%@). Si ya está libre, pásalo a otra cuenta, como tu cuenta principal.", account.name, money(account.balance)),
                fireAt = at,
                category = SAVINGS_CATEGORY,
                userInfo = mapOf("screen" to "account_transfer", "accountId" to uid(account.id)),
            )
        }
        return ReminderPlan(out) { it.startsWith(SAVINGS_PREFIX) }
    }

    // MARK: - El guardián: cuenta en negativo

    /** Si una cuenta (banco, efectivo, ahorros) quedó en negativo: al día siguiente a las 9. */
    fun negativeBalance(
        negativeAccounts: List<Account>,
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
    ): ReminderPlan {
        val cancel: (String) -> Boolean = { it == NotificationManager.negativeBalanceId }
        val account = negativeAccounts.minByOrNull { it.balance } ?: return ReminderPlan(emptyList(), cancel)
        val tomorrow = calendar.localDate(now).plusDays(1)
        val others = negativeAccounts.size - 1
        val othersText = when {
            others <= 0 -> ""
            others == 1 -> tr(" y hay 1 cuenta más en negativo")
            else -> tr(" y hay %@ cuentas más en negativo", others.toString())
        }
        val reminder = PlannedReminder.at(
            id = NotificationManager.negativeBalanceId,
            title = tr("«%@» sigue en negativo", account.name),
            body = tr(
                "Está en -%@%@. No se puede gastar dinero que no hay: ¿te falta anotar un ingreso o el gasto salió de otra cuenta? Toca para revisarlo.",
                money(account.balance.abs()),
                othersText,
            ),
            fireAt = atReminderHour(tomorrow, calendar),
        )
        return ReminderPlan(listOf(reminder), cancel)
    }

    /** Las cuentas que el guardián ve en negativo (`MoneyGuard.negativeAccounts`). */
    fun negativeAccounts(accounts: List<Account>): List<Account> =
        accounts.filter { !it.type.isLiability && it.balance.signum() < 0 }

    // MARK: - Pago y fecha de corte de tarjetas y préstamos

    /**
     * "Tu tarjeta vence el 15: debes $1,600 (mínimo $80)": 3 días antes y el mismo día a las 9,
     * si ese pago no se registró. Y la fecha de corte: 3 días antes, recordar pagar el total.
     */
    fun cardPayments(
        debts: List<Debt>,
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
        store: KeyValueStore = MonAviStores.standard,
    ): ReminderPlan {
        val due = debts.mapNotNull { debt ->
            if (debt.status == DebtStatus.PAID_OFF || debt.balance.signum() <= 0) return@mapNotNull null
            val day = debt.paymentDay ?: return@mapNotNull null
            val date = CreditCardSchedule.nextDueDate(day, now, calendar) ?: return@mapNotNull null
            if (CardPaymentTracker.isPaid(debt.id, date, calendar, store)) return@mapNotNull null
            debt to date
        }
            .sortedBy { it.second }
            .take(NotificationManager.maxCardPayments)

        val out = mutableListOf<PlannedReminder>()
        for ((debt, date) in due) {
            val what = if (debt.isCard) tr("tu %@", debt.creditor) else debt.creditor
            val amounts = tr("Debes %@ (mínimo %@).", money(debt.balance), money(debt.estimatedMinimum))
            val userInfo = mapOf("screen" to "card_payment", "debtId" to uid(debt.id))
            val dayText = SpanishDates.dayMonth(date, calendar.zone)
            val before = atReminderHour(calendar.addDays(date, -3), calendar)
            if (before > now) {
                out += PlannedReminder.at(
                    id = cardBeforeId(debt.id),
                    title = tr("En 3 días vence %@", what),
                    body = tr("%@ Vence el %@. Toca para registrar el pago y de qué cuenta sale.", amounts, dayText),
                    fireAt = before,
                    userInfo = userInfo,
                )
            }
            val dueAt = atReminderHour(date, calendar)
            if (dueAt > now) {
                out += PlannedReminder.at(
                    id = cardDueId(debt.id),
                    title = tr("Hoy vence %@", what),
                    body = tr("%@ Toca para registrar el pago y de qué cuenta salió el dinero.", amounts),
                    fireAt = dueAt,
                    timeSensitive = true,
                    userInfo = userInfo,
                )
            }
        }
        // Fecha de corte (1.1.5): 3 días antes. Como iOS, mira las primeras 20 deudas.
        var statements = 0
        for (debt in debts.take(20)) {
            if (statements >= NotificationManager.maxCardStatements) break
            if (debt.status == DebtStatus.PAID_OFF || debt.balance.signum() <= 0) continue
            val day = debt.statementDay ?: continue
            val date = CreditCardSchedule.nextDueDate(day, now, calendar) ?: continue
            val before = atReminderHour(calendar.addDays(date, -3), calendar)
            if (before <= now) continue
            out += PlannedReminder.at(
                id = cardStatementId(debt.id),
                title = tr("En 3 días corta %@", debt.creditor),
                body = tr("Corta el %@. Lo que debas al corte, págalo completo antes de la fecha de pago y no pagas intereses.", SpanishDates.dayMonth(date, calendar.zone)),
                fireAt = before,
                userInfo = mapOf("screen" to "card_payment", "debtId" to uid(debt.id)),
            )
            statements++
        }
        return ReminderPlan(out) { id -> cardPrefixes.any { id.startsWith(it) } }
    }

    // MARK: - Gastos que se repiten ("¿Este mes ya lo pagaste?")

    fun suggestedRecurring(
        suggestions: List<RecurringDetector.Suggestion>,
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
    ): ReminderPlan {
        val out = suggestions.take(NotificationManager.maxSuggestedRecurring).mapNotNull { suggestion ->
            val due = suggestion.nextDueDate(calendar) ?: return@mapNotNull null
            PlannedReminder.at(
                id = NotificationManager.suggestedId(suggestion.id),
                title = tr("¿Ya pagaste %@ este mes?", suggestion.name),
                body = tr(
                    "Pagaste %@ %@ (%@). ¿Lo registramos este mes? Mantén presionado para responder si fue el mismo monto u otro.",
                    suggestion.name,
                    suggestion.datesText,
                    money(suggestion.amount),
                ),
                fireAt = NotificationManager.suggestedReminderDate(due, now, calendar),
                category = SUGGESTED_CATEGORY,
                userInfo = buildMap {
                    put("suggestionKey", suggestion.id)
                    put("name", suggestion.name)
                    put("amount", suggestion.amount.toPlainString())
                    put("day", suggestion.dayOfMonth.toString())
                    put("accountId", suggestion.accountId)
                    put("category", suggestion.category ?: "")
                },
            )
        }
        return ReminderPlan(out) { it.startsWith(SUGGESTED_PREFIX) }
    }

    // MARK: - Recordatorio diario de anotar

    /** Textos del recordatorio diario; rotan un día tras otro. */
    fun dailyLogMessages(): List<String> = listOf(
        tr("¿Cómo te fue hoy con tus gastos? Anótalos en 10 segundos y mantén tus buenos hábitos."),
        tr("Antes de terminar el día: anota lo que gastaste y mira cómo vas."),
        tr("¿Pediste factura fiscal hoy? Escanéala en MonAvi y gana cashback 🧾"),
        tr("Tu día en números: ¿cuánto gastaste hoy? Anótalo y mantén tus buenos hábitos."),
        tr("Anotar tus gastos te acerca a tus metas y a nuevos cupones 🎁"),
    )

    /**
     * A la hora elegida (por defecto 8 p. m.) los próximos 7 días. Si hoy ya anotó algo,
     * empieza mañana. Apagado en Ajustes: solo se borran.
     */
    fun dailyLog(
        loggedToday: Boolean,
        enabled: Boolean,
        minutes: Int,
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
    ): ReminderPlan {
        val cancel: (String) -> Boolean = { it.startsWith(DAILY_LOG_PREFIX) }
        if (!enabled) return ReminderPlan(emptyList(), cancel)
        val clamped = NotificationManager.clampedDailyLogMinutes(minutes)
        val today = calendar.localDate(now)
        val messages = dailyLogMessages()
        val out = (0 until NotificationManager.dailyLogDays).mapNotNull { offset ->
            if (offset == 0 && loggedToday) return@mapNotNull null
            val fireAt = calendar.zoned(calendar.startOfDay(today.plusDays(offset.toLong())))
                .withHour(clamped / 60).withMinute(clamped % 60).withSecond(0).withNano(0).toInstant()
            if (fireAt <= now) return@mapNotNull null
            PlannedReminder.at(id = dailyLogId(offset), title = "MonAvi", body = messages[offset % messages.size], fireAt = fireAt)
        }
        return ReminderPlan(out, cancel)
    }

    // MARK: - «Escanea la factura de este pago» (1.1.5)

    /**
     * Un pago con tarjeta detectado en un comercio: a la hora (de noche, a las 8:30 de la mañana),
     * «Escanea la factura de este pago y gana 1%». Solo Panamá (facturas de la DGI). Al menos un
     * minuto después de ahora, como el `max(60, ...)` de iOS. null fuera de Panamá.
     */
    fun receiptScan(
        transactionId: String,
        merchant: String?,
        amount: BigDecimal,
        partnerName: String?,
        paidAt: Instant = Instant.now(),
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
        country: AppCountry = AppCountry.current,
    ): PlannedReminder? {
        if (country != AppCountry.PANAMA) return null
        val moneyText = MoneyFormat.appCurrency(amount.abs(), country)
        val name = merchant?.trim().orEmpty()
        val body = when {
            partnerName != null -> tr("Pagaste %@ en %@, comercio aliado. Escanéala y ganas tu cashback más el bono por pagar con tarjeta.", moneyText, partnerName)
            name.isNotEmpty() -> tr("Pagaste %@ en %@. Toca y la cámara se abre lista; la factura queda unida a ese gasto.", moneyText, name)
            // iOS dice "con Apple Pay"; en Android el pago llega del aviso del banco.
            else -> tr("Pagaste %@ con tu tarjeta. Toca y la cámara se abre lista; la factura queda unida a ese gasto.", moneyText)
        }
        val fireAt = maxOf(NotificationManager.receiptScanFireDate(paidAt, calendar), now.plusSeconds(60))
        return PlannedReminder.at(
            id = NotificationManager.receiptScanReminderId(transactionId),
            title = tr("🧾 Escanea la factura de este pago y gana 1%"),
            body = body,
            fireAt = fireAt,
            userInfo = mapOf("screen" to "scan_expense", "transactionId" to uid(transactionId)),
            thread = PlannedReminder.THREAD_RECEIPTS,
        )
    }

    /**
     * Máximo [NotificationManager.maxReceiptScanReminders] pendientes: con uno nuevo, se caen los
     * más viejos (los que sonarían antes). Devuelve los ids que hay que borrar.
     */
    fun receiptScanOverflow(pending: List<PlannedReminder>, newId: String): List<String> {
        val others = pending.filter { it.id.startsWith(NotificationManager.receiptScanPrefix) && it.id != newId }
            .sortedBy { it.fireAtEpochMillis }
        val overflow = others.size - (NotificationManager.maxReceiptScanReminders - 1)
        return if (overflow > 0) others.take(overflow).map { it.id } else emptyList()
    }

    // MARK: - Categorías con botones (registerNotificationCategories de iOS)

    const val SAVINGS_CATEGORY = "SAVINGS_AVAILABLE"
    const val SAVINGS_TRANSFER_ACTION = "SAVINGS_TRANSFER"
    const val SAVINGS_NOT_YET_ACTION = "SAVINGS_NOT_YET"
    const val SUGGESTED_CATEGORY = "SUGGESTED_RECURRING"
    const val SUGGESTED_SAME_ACTION = "SUGGESTED_SAME"
    const val SUGGESTED_OTHER_ACTION = "SUGGESTED_OTHER"
    const val SUGGESTED_NOT_YET_ACTION = "SUGGESTED_NOT_YET"
    const val SUGGESTED_DISMISS_ACTION = "SUGGESTED_DISMISS"
}
