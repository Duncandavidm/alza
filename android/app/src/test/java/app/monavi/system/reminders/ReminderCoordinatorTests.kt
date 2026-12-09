package app.monavi.system.reminders

import app.monavi.core.AppCountry
import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.MonAviCalendar
import app.monavi.core.MonAviStores
import app.monavi.core.notifications.NotificationManager
import app.monavi.data.model.Bill
import app.monavi.data.model.BillPriority
import app.monavi.data.model.BillStatus
import app.monavi.data.model.MovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** El motor falso: lo que en iOS guarda `UNUserNotificationCenter`. */
class FakeReminderEngine : ReminderEngine {
    val scheduled = linkedMapOf<String, PlannedReminder>()
    val delivered = mutableListOf<PlannedReminder>()
    val cancelledDelivered = mutableListOf<String>()
    var removedAll = 0

    override fun schedule(reminder: PlannedReminder) { scheduled[reminder.id] = reminder }
    override fun cancel(ids: Collection<String>, delivered: Boolean) {
        ids.forEach { scheduled.remove(it) }
        if (delivered) cancelledDelivered += ids
    }
    override fun pending(): List<PlannedReminder> = scheduled.values.toList()
    override fun deliverNow(reminder: PlannedReminder) { delivered += reminder }
    override fun removeAll() { scheduled.clear(); removedAll++ }
}

/** Borrar y volver a programar cada tipo de aviso, como NotificationManager.swift. */
class ReminderCoordinatorTests {
    private val calendar = MonAviCalendar(ZoneId.of("America/Panama"), firstWeekday = 1)
    private val now = calendar.date(2026, 12, 9, 10)
    private val store = InMemoryKeyValueStore()
    private val engine = FakeReminderEngine()
    private val coordinator = ReminderCoordinator(
        engine = engine,
        settings = ReminderSettings { store },
        store = { store },
        clock = { now },
        calendar = { calendar },
    )

    @Before
    fun setUp() {
        MonAviStores.standard = InMemoryKeyValueStore()
        AppCountry.current = AppCountry.PANAMA
    }

    private fun bill(id: String, dueDate: String, status: BillStatus = BillStatus.PENDIENTE) = Bill(
        id = id, userId = "u", accountId = "a", name = "Agua", amount = BigDecimal("20"), dueDate = dueDate,
        movementType = MovementType.GASTO, priority = BillPriority.NORMAL, status = status, createdAt = now, updatedAt = now,
    )

    @Test
    fun reschedulingRemovesRemindersOfDeletedOrPaidBills() {
        engine.schedule(PlannedReminder.at("daily-log-2", "MonAvi", "x", now.plusSeconds(3600)))
        coordinator.scheduleBillReminders(listOf(bill("aaaaaaaa-0000-0000-0000-000000000001", "2026-12-20"), bill("aaaaaaaa-0000-0000-0000-000000000002", "2026-12-21")))
        assertEquals(7, engine.scheduled.size)

        coordinator.scheduleBillReminders(listOf(bill("aaaaaaaa-0000-0000-0000-000000000001", "2026-12-20", status = BillStatus.PAGADA)))
        assertEquals(listOf("daily-log-2"), engine.scheduled.keys.toList())
    }

    @Test
    fun leadDaysAndDailyLogComeFromSettings() {
        store.putString(NotificationManager.reminderLeadDaysKey, "5")
        coordinator.scheduleBillReminders(listOf(bill("aaaaaaaa-0000-0000-0000-000000000001", "2026-12-20")))
        assertEquals(calendar.date(2026, 12, 15, 9), engine.scheduled["bill-lead-AAAAAAAA-0000-0000-0000-000000000001"]?.fireAt)

        store.putString(NotificationManager.dailyLogTimeKey, "${21 * 60 + 15}")
        coordinator.scheduleDailyLogReminders(loggedToday = false)
        assertEquals(calendar.date(2026, 12, 9, 21, 15), engine.scheduled["daily-log-0"]?.fireAt)

        // Apagado en Ajustes (se guarda como booleano nativo: "false").
        store.putString(NotificationManager.dailyLogReminderKey, "false")
        coordinator.scheduleDailyLogReminders(loggedToday = false)
        assertTrue(engine.scheduled.keys.none { it.startsWith("daily-log-") })
    }

    @Test
    fun defaultSettingsMatchIos() {
        val settings = ReminderSettings { InMemoryKeyValueStore() }
        assertEquals(3, settings.leadDays)
        assertEquals(true, settings.dailyLogEnabled)
        assertEquals(20 * 60, settings.dailyLogMinutes)
        val zero = InMemoryKeyValueStore().apply { putString(NotificationManager.reminderLeadDaysKey, "0") }
        assertEquals(3, ReminderSettings { zero }.leadDays)
    }

    @Test
    fun receiptScanCancelAlsoClearsTheDeliveredOne() {
        coordinator.scheduleReceiptScanReminder("eeeeeeee-0000-0000-0000-000000000001", "Tienda", BigDecimal("3"), null, paidAt = now)
        coordinator.scheduleReceiptScanReminder("eeeeeeee-0000-0000-0000-000000000002", "Tienda", BigDecimal("3"), null, paidAt = now.plusSeconds(60))
        coordinator.scheduleReceiptScanReminder("eeeeeeee-0000-0000-0000-000000000003", "Tienda", BigDecimal("3"), null, paidAt = now.plusSeconds(120))
        assertEquals(
            listOf("receipt-scan-EEEEEEEE-0000-0000-0000-000000000002", "receipt-scan-EEEEEEEE-0000-0000-0000-000000000003"),
            engine.scheduled.keys.toList(),
        )
        coordinator.cancelReceiptScanReminder("eeeeeeee-0000-0000-0000-000000000003")
        assertEquals(listOf("receipt-scan-EEEEEEEE-0000-0000-0000-000000000003"), engine.cancelledDelivered)
        assertEquals(1, engine.scheduled.size)
    }

    @Test
    fun partnerHintGoesOutOncePerMerchantPerDay() {
        coordinator.sendPartnerCardPaymentHint("Super 99")
        coordinator.sendPartnerCardPaymentHint("Super 99")
        coordinator.sendPartnerCardPaymentHint("Farmacia")
        assertEquals(listOf("Pagaste en Super 99 💳", "Pagaste en Farmacia 💳"), engine.delivered.map { it.title })
        assertEquals("points", engine.delivered.first().userInfo["screen"])
    }

    @Test
    fun surplusAdviceAndRemoveAll() {
        coordinator.sendSurplusAdvice("Abona a tu tarjeta.")
        assertEquals("Te sobró dinero: qué hacer con él", engine.delivered.single().title)
        assertTrue(engine.delivered.single().id.startsWith("surplus-advice-"))
        coordinator.scheduleDailyLogReminders(loggedToday = false)
        coordinator.removeAllScheduled()
        assertTrue(engine.scheduled.isEmpty())
        assertEquals(1, engine.removedAll)
    }

    @Test
    fun savingsReminderIsRemovedAfterTheTransfer() {
        engine.schedule(PlannedReminder.at(NotificationManager.savingsId("dddddddd-0000-0000-0000-000000000001"), "t", "b", now.plusSeconds(60)))
        coordinator.removeSavingsAvailability("dddddddd-0000-0000-0000-000000000001")
        assertTrue(engine.scheduled.isEmpty())
    }

    @Test
    fun withoutAnInstalledEngineEverythingIsANoOp() {
        val previous = Reminders.coordinator
        Reminders.coordinator = null
        try {
            Reminders.scheduleBillReminders(listOf(bill("x", "2026-12-20")))
            Reminders.removeAllScheduled()
            Reminders.refreshAll("u")
        } finally {
            Reminders.coordinator = previous
        }
    }
}

/** Lo guardado para volver a programar después de reiniciar el teléfono. */
class ReminderStoreTests {
    private val now: Instant = Instant.parse("2026-12-09T15:00:00Z")

    @Test
    fun putReplacesByIdAndRemoveDeletes() {
        val store = ReminderStore(InMemoryKeyValueStore())
        store.put(PlannedReminder.at("a", "uno", "b", now))
        store.put(PlannedReminder.at("a", "dos", "b", now))
        store.put(PlannedReminder.at("b", "tres", "b", now, category = "X", userInfo = mapOf("screen" to "home")))
        assertEquals(listOf("a", "b"), store.all().map { it.id })
        assertEquals("dos", store.get("a")?.title)
        assertEquals(mapOf("screen" to "home"), store.get("b")?.userInfo)
        store.remove(listOf("a"))
        assertNull(store.get("a"))
        store.clear()
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun rearmReschedulesFutureDeliversRecentMissesAndDropsTheRest() {
        val store = ReminderStore(InMemoryKeyValueStore())
        store.put(PlannedReminder.at("card-due-1", "t", "b", now.plusSeconds(3600)))
        store.put(PlannedReminder.at("bill-overdue-1", "t", "b", now.minus(Duration.ofMinutes(20))))
        store.put(PlannedReminder.at("daily-log-0", "t", "b", now.minus(Duration.ofMinutes(20))))
        store.put(PlannedReminder.at("bill-late-1", "t", "b", now.minus(Duration.ofHours(5))))
        val plan = store.planRearm(now)
        assertEquals(listOf("card-due-1"), plan.reschedule.map { it.id })
        assertEquals(listOf("bill-overdue-1"), plan.deliverNow.map { it.id })
        assertEquals(listOf("daily-log-0", "bill-late-1"), plan.drop.map { it.id })
    }

    @Test
    fun reminderSurvivesAJsonRoundTrip() {
        val reminder = PlannedReminder.at(
            "recurring-due-X", "Hoy toca pagar Luz", "cuerpo", now, timeSensitive = true,
            category = NotificationManager.recurringExpenseCategory, userInfo = mapOf(NotificationManager.recurringIdKey to "X"),
        )
        assertEquals(reminder, PlannedReminder.fromJson(reminder.toJson()))
        assertNull(PlannedReminder.fromJson("no es json"))
    }
}
