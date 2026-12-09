package app.monavi.system.reminders

import app.monavi.core.AppCountry
import app.monavi.core.CardPaymentTracker
import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.MonAviCalendar
import app.monavi.core.MonAviStores
import app.monavi.core.notifications.NotificationManager
import app.monavi.core.recurring.RecurringDetector
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.Bill
import app.monavi.data.model.BillPriority
import app.monavi.data.model.BillStatus
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.MovementType
import app.monavi.data.model.RecurrenceFrequency
import app.monavi.data.model.RecurringTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

/** Qué avisos se programan, cuándo y con qué id (reglas de NotificationManager.swift). */
class ReminderPlannerTests {
    private val zone: ZoneId = ZoneId.of("America/Panama")
    private val calendar = MonAviCalendar(zone, firstWeekday = 1)
    private val userId = "11111111-1111-1111-1111-111111111111"

    /** Miércoles 9 de diciembre de 2026, 10:00 en Panamá. */
    private val now = at(2026, 12, 9, 10)

    private fun at(year: Int, month: Int, day: Int, hour: Int = 9, minute: Int = 0): Instant =
        calendar.date(year, month, day, hour, minute)

    @Before
    fun setUp() {
        MonAviStores.standard = InMemoryKeyValueStore()
        MonAviStores.shared = InMemoryKeyValueStore()
        AppCountry.current = AppCountry.PANAMA
    }

    private fun bill(
        id: String = "aaaaaaaa-0000-0000-0000-000000000001",
        dueDate: String,
        status: BillStatus = BillStatus.PENDIENTE,
        priority: BillPriority = BillPriority.NORMAL,
        name: String = "Luz",
    ) = Bill(
        id = id, userId = userId, accountId = userId, name = name, amount = BigDecimal("52.30"), dueDate = dueDate,
        movementType = MovementType.GASTO, priority = priority, status = status, createdAt = now, updatedAt = now,
    )

    private fun recurring(
        id: String = "bbbbbbbb-0000-0000-0000-000000000001",
        name: String = "Internet",
        type: MovementType = MovementType.GASTO,
        day: Int = 15,
        frequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY,
        weekday: Int? = null,
        active: Boolean = true,
        lastLoggedOn: Instant? = null,
    ) = RecurringTransaction(
        id = id, userId = userId, accountId = userId, name = name, amount = BigDecimal("40"), movementType = type,
        dayOfMonth = day, frequency = frequency, weekday = weekday, active = active, lastLoggedOn = lastLoggedOn,
        createdAt = now, updatedAt = now,
    )

    private fun debt(
        id: String = "cccccccc-0000-0000-0000-000000000001",
        creditor: String = "Visa",
        balance: String = "1600",
        paymentDay: Int? = 15,
        statementDay: Int? = null,
        status: DebtStatus = DebtStatus.ACTIVE,
    ) = Debt(
        id = id, userId = userId, creditor = creditor, balance = BigDecimal(balance), creditLimit = BigDecimal("2000"),
        minimumPayment = BigDecimal("80"), isOverdue = false, status = status, createdAt = now, updatedAt = now,
        paymentDay = paymentDay, statementDay = statementDay,
    )

    private fun account(
        id: String = "dddddddd-0000-0000-0000-000000000001",
        name: String = "Ahorros",
        balance: String = "500",
        type: AccountType = AccountType.SAVINGS,
        availableOn: String? = null,
    ) = Account(
        id = id, userId = userId, name = name, type = type, balance = BigDecimal(balance), currency = "USD",
        createdAt = now, updatedAt = now, availableOn = availableOn,
    )

    // MARK: - Cuentas por pagar

    @Test
    fun billGetsLeadDueAndLateRemindersAtNine() {
        val plan = ReminderPlanner.bills(listOf(bill(dueDate = "2026-12-20")), leadDays = 3, now = now, calendar = calendar)
        assertEquals(
            listOf(
                "bill-lead-AAAAAAAA-0000-0000-0000-000000000001",
                "bill-overdue-AAAAAAAA-0000-0000-0000-000000000001",
                "bill-late-AAAAAAAA-0000-0000-0000-000000000001",
            ),
            plan.ids,
        )
        val (lead, due, late) = plan.schedule
        assertEquals(at(2026, 12, 17), lead.fireAt)
        assertEquals("Cuenta por vencer", lead.title)
        assertEquals("Recuerda tu pago de Luz por $52.30 — vence en 3 días.", lead.body)
        assertFalse(lead.timeSensitive)
        // El día de la columna, no el anterior (iOS lo corre un día en Panamá).
        assertEquals(at(2026, 12, 20), due.fireAt)
        assertEquals("Cuenta vence hoy", due.title)
        assertTrue(due.timeSensitive)
        assertEquals(at(2026, 12, 21), late.fireAt)
        assertEquals("Luz por $52.30 venció ayer y sigue pendiente. ¿Ya la pagaste? Regístralo en MonAvi.", late.body)
    }

    @Test
    fun singleLeadDayHasNoPluralAndHighPriorityIsMentioned() {
        val plan = ReminderPlanner.bills(listOf(bill(dueDate = "2026-12-20", priority = BillPriority.CRITICA)), leadDays = 1, now = now, calendar = calendar)
        assertEquals("Recuerda tu pago de Luz por $52.30 — vence en 1 día — prioridad critica.", plan.schedule.first().body)
        assertEquals(at(2026, 12, 19), plan.schedule.first().fireAt)
    }

    @Test
    fun leadReminderIsSkippedWhenItsDayAlreadyStarted() {
        // Vence el 12 con 3 días: el aviso de antes caería hoy (9), ya empezado, como en iOS.
        val plan = ReminderPlanner.bills(listOf(bill(dueDate = "2026-12-12")), leadDays = 3, now = now, calendar = calendar)
        assertEquals(listOf("bill-overdue-", "bill-late-"), plan.ids.map { it.substringBefore("AAAA") })
    }

    @Test
    fun paidBillsAndOldBillsGetNothingButYesterdaysStillGetsTheLateOne() {
        val early = at(2026, 12, 9, 8)
        val plan = ReminderPlanner.bills(
            listOf(
                bill(id = "aaaaaaaa-0000-0000-0000-000000000002", dueDate = "2026-12-20", status = BillStatus.PAGADA),
                bill(id = "aaaaaaaa-0000-0000-0000-000000000003", dueDate = "2026-12-01"),
                bill(id = "aaaaaaaa-0000-0000-0000-000000000004", dueDate = "2026-12-08"),
            ),
            leadDays = 3, now = early, calendar = calendar,
        )
        assertEquals(listOf("bill-late-AAAAAAAA-0000-0000-0000-000000000004"), plan.ids)
        assertEquals(at(2026, 12, 9), plan.schedule.single().fireAt)
    }

    @Test
    fun onlyTheEightMostUrgentBillsAreScheduled() {
        val bills = (10..21).map { day -> bill(id = "aaaaaaaa-0000-0000-0000-0000000000$day", dueDate = "2026-12-$day") }.reversed()
        val plan = ReminderPlanner.bills(bills, leadDays = 3, now = now, calendar = calendar)
        val billIds = plan.ids.map { it.substringAfterLast("-") }.distinct()
        assertEquals(NotificationManager.maxBills, billIds.size)
        assertEquals((10..17).map { "0000000000$it" }, billIds)
    }

    @Test
    fun billPlanReplacesEveryBillReminderButNothingElse() {
        val plan = ReminderPlanner.bills(emptyList(), leadDays = 3, now = now, calendar = calendar)
        assertTrue(plan.shouldCancel("bill-lead-OLD"))
        assertTrue(plan.shouldCancel("bill-overdue-OLD"))
        assertTrue(plan.shouldCancel("bill-late-OLD"))
        assertFalse(plan.shouldCancel("card-due-OLD"))
        assertFalse(plan.shouldCancel("daily-log-0"))
    }

    // MARK: - Pagos fijos

    @Test
    fun monthlyExpenseGetsLeadAndDueWithButtons() {
        val plan = ReminderPlanner.recurring(listOf(recurring()), leadDays = 3, now = now, calendar = calendar)
        assertEquals(listOf("recurring-BBBBBBBB-0000-0000-0000-000000000001", "recurring-due-BBBBBBBB-0000-0000-0000-000000000001"), plan.ids)
        val (lead, due) = plan.schedule
        assertEquals(at(2026, 12, 12), lead.fireAt)
        assertEquals("Pago fijo por vencer", lead.title)
        assertEquals("Recuerda tu pago de Internet por $40.00 — vence en 3 días.", lead.body)
        assertEquals(at(2026, 12, 15), due.fireAt)
        assertEquals("Hoy toca pagar Internet", due.title)
        assertEquals(NotificationManager.recurringExpenseCategory, due.category)
        assertEquals("BBBBBBBB-0000-0000-0000-000000000001", due.userInfo[NotificationManager.recurringIdKey])
        assertTrue(due.timeSensitive)
    }

    @Test
    fun incomeHasNoLeadReminderAndAsksIfItArrived() {
        val plan = ReminderPlanner.recurring(listOf(recurring(name = "Salario", type = MovementType.INGRESO)), leadDays = 3, now = now, calendar = calendar)
        val due = plan.schedule.single()
        assertEquals("¿Ya recibiste Salario?", due.title)
        assertEquals("Hoy es el día de Salario ($40.00). ¿Ya lo recibiste? Mantén presionado para registrarlo.", due.body)
        assertEquals(NotificationManager.recurringIncomeCategory, due.category)
        assertFalse(due.timeSensitive)
    }

    @Test
    fun loggedDailyAndInactiveRecurringGetNothing() {
        val plan = ReminderPlanner.recurring(
            listOf(
                recurring(id = "bbbbbbbb-0000-0000-0000-000000000002", lastLoggedOn = at(2026, 12, 2, 12)),
                recurring(id = "bbbbbbbb-0000-0000-0000-000000000003", frequency = RecurrenceFrequency.DAILY),
                recurring(id = "bbbbbbbb-0000-0000-0000-000000000004", active = false),
            ),
            leadDays = 3, now = now, calendar = calendar,
        )
        assertTrue(plan.schedule.isEmpty())
    }

    @Test
    fun weeklyRecurringUsesItsWeekday() {
        // Viernes (6): el 11 de diciembre de 2026.
        val plan = ReminderPlanner.recurring(
            listOf(recurring(frequency = RecurrenceFrequency.WEEKLY, weekday = 6)),
            leadDays = 3, now = now, calendar = calendar,
        )
        assertEquals(listOf(at(2026, 12, 11)), plan.schedule.filter { it.id.startsWith("recurring-due-") }.map { it.fireAt })
    }

    @Test
    fun snoozeSurvivesWhileThePaymentIsStillPending() {
        val pending = recurring()
        val plan = ReminderPlanner.recurring(listOf(pending), leadDays = 3, now = now, calendar = calendar)
        assertFalse(plan.shouldCancel(NotificationManager.recurringSnoozeId(pending.id)))
        assertTrue(plan.shouldCancel(NotificationManager.recurringSnoozeId("bbbbbbbb-0000-0000-0000-000000000009")))
        assertTrue(plan.shouldCancel("recurring-due-BBBBBBBB-0000-0000-0000-000000000009"))
        assertTrue(plan.shouldCancel("recurring-BBBBBBBB-0000-0000-0000-000000000009"))
        assertFalse(plan.shouldCancel("bill-lead-X"))
    }

    // MARK: - Tarjetas

    @Test
    fun cardPaymentRemindsThreeDaysBeforeAndOnTheDay() {
        val plan = ReminderPlanner.cardPayments(listOf(debt()), now = now, calendar = calendar, store = InMemoryKeyValueStore())
        assertEquals(listOf("card-before-CCCCCCCC-0000-0000-0000-000000000001", "card-due-CCCCCCCC-0000-0000-0000-000000000001"), plan.ids)
        val (before, due) = plan.schedule
        assertEquals(at(2026, 12, 12), before.fireAt)
        assertEquals("En 3 días vence tu Visa", before.title)
        assertEquals("Debes $1,600.00 (mínimo $80.00). Vence el 15 de diciembre. Toca para registrar el pago y de qué cuenta sale.", before.body)
        assertEquals(at(2026, 12, 15), due.fireAt)
        assertEquals("Hoy vence tu Visa", due.title)
        assertTrue(due.timeSensitive)
        assertEquals(mapOf("screen" to "card_payment", "debtId" to "CCCCCCCC-0000-0000-0000-000000000001"), due.userInfo)
    }

    @Test
    fun paidCardOrPaidOffDebtGetsNoPaymentReminder() {
        val store = InMemoryKeyValueStore()
        CardPaymentTracker.markPaid("cccccccc-0000-0000-0000-000000000001", on = now, calendar = calendar, store = store)
        val plan = ReminderPlanner.cardPayments(
            listOf(debt(), debt(id = "cccccccc-0000-0000-0000-000000000002", status = DebtStatus.PAID_OFF)),
            now = now, calendar = calendar, store = store,
        )
        assertTrue(plan.schedule.isEmpty())
    }

    @Test
    fun statementDayRemindsThreeDaysBefore() {
        val plan = ReminderPlanner.cardPayments(
            listOf(debt(paymentDay = null, statementDay = 20, creditor = "Mastercard")),
            now = now, calendar = calendar, store = InMemoryKeyValueStore(),
        )
        val statement = plan.schedule.single()
        assertEquals("card-statement-CCCCCCCC-0000-0000-0000-000000000001", statement.id)
        assertEquals(at(2026, 12, 17), statement.fireAt)
        assertEquals("En 3 días corta Mastercard", statement.title)
        assertEquals("Corta el 20 de diciembre. Lo que debas al corte, págalo completo antes de la fecha de pago y no pagas intereses.", statement.body)
        assertTrue(plan.shouldCancel("card-due-OLD"))
    }

    @Test
    fun atMostThreeCardsAndThreeStatements() {
        val debts = (1..6).map { debt(id = "cccccccc-0000-0000-0000-00000000000$it", paymentDay = 14 + it, statementDay = 20 + it) }
        val plan = ReminderPlanner.cardPayments(debts, now = now, calendar = calendar, store = InMemoryKeyValueStore())
        assertEquals(NotificationManager.maxCardPayments * 2, plan.ids.count { it.startsWith("card-before-") || it.startsWith("card-due-") })
        assertEquals(NotificationManager.maxCardStatements, plan.ids.count { it.startsWith("card-statement-") })
    }

    // MARK: - Ahorro y guardián

    @Test
    fun lockedSavingsRemindOnTheirDay() {
        val plan = ReminderPlanner.savingsAvailability(
            listOf(account(availableOn = "2026-12-20"), account(id = "dddddddd-0000-0000-0000-000000000002", balance = "0", availableOn = "2026-12-21"), account(id = "dddddddd-0000-0000-0000-000000000003")),
            now = now, calendar = calendar,
        )
        val reminder = plan.schedule.single()
        assertEquals("savings-available-DDDDDDDD-0000-0000-0000-000000000001", reminder.id)
        assertEquals(at(2026, 12, 20), reminder.fireAt)
        assertEquals("¿Ya está disponible tu dinero de Ahorros?", reminder.title)
        assertEquals(ReminderPlanner.SAVINGS_CATEGORY, reminder.category)
        assertEquals("account_transfer", reminder.userInfo["screen"])
    }

    @Test
    fun negativeBalanceRemindsTomorrowAboutTheWorstAccount() {
        val accounts = listOf(
            account(name = "Banco", type = AccountType.CHECKING, balance = "-20"),
            account(id = "dddddddd-0000-0000-0000-000000000002", name = "Efectivo", type = AccountType.CASH, balance = "-75.5"),
            account(id = "dddddddd-0000-0000-0000-000000000003", name = "Visa", type = AccountType.CREDIT_CARD, balance = "-900"),
        )
        val negatives = ReminderPlanner.negativeAccounts(accounts)
        assertEquals(listOf("Banco", "Efectivo"), negatives.map { it.name })
        val reminder = ReminderPlanner.negativeBalance(negatives, now = now, calendar = calendar).schedule.single()
        assertEquals(NotificationManager.negativeBalanceId, reminder.id)
        assertEquals(at(2026, 12, 10), reminder.fireAt)
        assertEquals("«Efectivo» sigue en negativo", reminder.title)
        assertTrue(reminder.body.startsWith("Está en -$75.50 y hay 1 cuenta más en negativo. No se puede gastar dinero que no hay"))
    }

    @Test
    fun noNegativeAccountOnlyCancels() {
        val plan = ReminderPlanner.negativeBalance(emptyList(), now = now, calendar = calendar)
        assertTrue(plan.schedule.isEmpty())
        assertTrue(plan.shouldCancel(NotificationManager.negativeBalanceId))
    }

    // MARK: - Gastos que se repiten

    @Test
    fun suggestedRecurringCarriesWhatTheButtonsNeed() {
        val suggestion = RecurringDetector.Suggestion(
            id = "luz", name = "Luz", amount = BigDecimal("52.30"), dayOfMonth = 12, accountId = userId, category = "servicios",
            monthsText = "octubre y noviembre", datesText = "el 12 de octubre y el 13 de noviembre",
            lastDate = at(2026, 11, 13, 12), paidThisMonth = false,
        )
        val reminder = ReminderPlanner.suggestedRecurring(listOf(suggestion), now = now, calendar = calendar).schedule.single()
        assertEquals("suggested-recurring-luz", reminder.id)
        assertEquals("¿Ya pagaste Luz este mes?", reminder.title)
        assertEquals(at(2026, 12, 12), reminder.fireAt)
        assertEquals(ReminderPlanner.SUGGESTED_CATEGORY, reminder.category)
        assertEquals("52.30", reminder.userInfo["amount"])
        assertEquals("12", reminder.userInfo["day"])
        assertEquals("servicios", reminder.userInfo["category"])
    }

    // MARK: - Recordatorio diario

    @Test
    fun dailyLogCoversTheNextSevenDaysAtTheChosenTime() {
        val plan = ReminderPlanner.dailyLog(loggedToday = false, enabled = true, minutes = 20 * 60, now = now, calendar = calendar)
        assertEquals((0..6).map { "daily-log-$it" }, plan.ids)
        assertEquals(at(2026, 12, 9, 20), plan.schedule.first().fireAt)
        assertEquals(at(2026, 12, 15, 20), plan.schedule.last().fireAt)
        assertEquals("MonAvi", plan.schedule.first().title)
        assertEquals("¿Cómo te fue hoy con tus gastos? Anótalos en 10 segundos y mantén tus buenos hábitos.", plan.schedule.first().body)
        assertEquals(plan.schedule[0].body, plan.schedule[5].body)
    }

    @Test
    fun dailyLogStartsTomorrowWhenAlreadyLoggedOrTooLate() {
        val logged = ReminderPlanner.dailyLog(loggedToday = true, enabled = true, minutes = 20 * 60, now = now, calendar = calendar)
        assertEquals((1..6).map { "daily-log-$it" }, logged.ids)
        val late = ReminderPlanner.dailyLog(loggedToday = false, enabled = true, minutes = 8 * 60 + 30, now = now, calendar = calendar)
        assertEquals(at(2026, 12, 10, 8, 30), late.schedule.first().fireAt)
    }

    @Test
    fun dailyLogOffOnlyCancelsAndCorruptTimeFallsBackToEightPm() {
        val off = ReminderPlanner.dailyLog(loggedToday = false, enabled = false, minutes = 20 * 60, now = now, calendar = calendar)
        assertTrue(off.schedule.isEmpty())
        assertTrue(off.shouldCancel("daily-log-3"))
        val corrupt = ReminderPlanner.dailyLog(loggedToday = false, enabled = true, minutes = 5000, now = now, calendar = calendar)
        assertEquals(at(2026, 12, 9, 20), corrupt.schedule.first().fireAt)
    }

    // MARK: - «Escanea la factura de este pago»

    @Test
    fun receiptScanFiresAnHourLaterOrNextMorning() {
        val id = "eeeeeeee-0000-0000-0000-000000000001"
        val afternoon = ReminderPlanner.receiptScan(id, "Super 99", BigDecimal("-12.5"), null, paidAt = now, now = now, calendar = calendar)!!
        assertEquals("receipt-scan-EEEEEEEE-0000-0000-0000-000000000001", afternoon.id)
        assertEquals(at(2026, 12, 9, 11), afternoon.fireAt)
        assertEquals("🧾 Escanea la factura de este pago y gana 1%", afternoon.title)
        assertEquals("Pagaste $12.50 en Super 99. Toca y la cámara se abre lista; la factura queda unida a ese gasto.", afternoon.body)
        assertEquals(mapOf("screen" to "scan_expense", "transactionId" to "EEEEEEEE-0000-0000-0000-000000000001"), afternoon.userInfo)
        assertEquals(PlannedReminder.THREAD_RECEIPTS, afternoon.thread)

        val night = at(2026, 12, 9, 22, 30)
        val nightReminder = ReminderPlanner.receiptScan(id, null, BigDecimal("8"), "Farmacia", paidAt = night, now = night, calendar = calendar)!!
        assertEquals(at(2026, 12, 10, 8, 30), nightReminder.fireAt)
        assertEquals("Pagaste $8.00 en Farmacia, comercio aliado. Escanéala y ganas tu cashback más el bono por pagar con tarjeta.", nightReminder.body)
    }

    @Test
    fun receiptScanIsOnlyForPanamaAndNeverInThePast() {
        assertNull(ReminderPlanner.receiptScan("x", "Tienda", BigDecimal.ONE, null, now = now, calendar = calendar, country = AppCountry.COLOMBIA))
        val old = ReminderPlanner.receiptScan("x", " ", BigDecimal.ONE, null, paidAt = at(2026, 12, 1, 12), now = now, calendar = calendar)!!
        assertEquals(now.plusSeconds(60), old.fireAt)
        assertEquals("Pagaste $1.00 con tu tarjeta. Toca y la cámara se abre lista; la factura queda unida a ese gasto.", old.body)
    }

    @Test
    fun receiptScanKeepsAtMostTwoPending() {
        fun pending(id: String, hour: Int) = PlannedReminder.at(NotificationManager.receiptScanReminderId(id), "t", "b", at(2026, 12, 9, hour))
        val existing = listOf(pending("a", 14), pending("b", 12), PlannedReminder.at("daily-log-0", "t", "b", now))
        // Dos pendientes + uno nuevo: se cae el que sonaría antes ("b", a las 12).
        assertEquals(
            listOf(NotificationManager.receiptScanReminderId("b")),
            ReminderPlanner.receiptScanOverflow(existing, NotificationManager.receiptScanReminderId("c")),
        )
        assertEquals(
            listOf(NotificationManager.receiptScanReminderId("b"), NotificationManager.receiptScanReminderId("a")),
            ReminderPlanner.receiptScanOverflow(existing + pending("z", 16), NotificationManager.receiptScanReminderId("c")),
        )
        assertTrue(ReminderPlanner.receiptScanOverflow(listOf(pending("a", 14)), NotificationManager.receiptScanReminderId("c")).isEmpty())
        assertTrue(ReminderPlanner.receiptScanOverflow(listOf(pending("c", 14)), NotificationManager.receiptScanReminderId("c")).isEmpty())
    }

    // MARK: - Tope de avisos

    @Test
    fun everyPlanStaysWithinItsBudget() {
        val bills = (10..25).map { bill(id = "aaaaaaaa-0000-0000-0000-0000000000$it", dueDate = "2026-12-$it") }
        val items = (10..25).map { recurring(id = "bbbbbbbb-0000-0000-0000-0000000000$it", day = it) }
        assertTrue(ReminderPlanner.bills(bills, 3, now, calendar).schedule.size <= NotificationManager.maxBills * NotificationManager.remindersPerBill)
        assertTrue(ReminderPlanner.recurring(items, 3, now, calendar).schedule.size <= NotificationManager.maxRecurring * NotificationManager.remindersPerRecurring)
        assertTrue(NotificationManager.worstCaseScheduledCount < 64)
    }
}
