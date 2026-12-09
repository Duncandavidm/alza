package app.monavi.system.widgets

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.monavi.core.AppCountry
import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.MonAviCalendar
import app.monavi.data.model.Budget
import app.monavi.data.model.BudgetPeriod
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant

// Pruebas del armado y guardado de los snapshots de los widgets (DayWidgetUpdater.snapshot y
// BudgetsViewModel.publishWidgetSnapshot de iOS).
class WidgetSnapshotsTest {
    private val calendar = MonAviCalendar(zone = MonAviCalendar.PANAMA_ZONE, firstWeekday = 1)
    private val now = calendar.date(2026, 12, 9, 15, 30)

    private fun tx(
        id: String,
        amount: String,
        type: MovementType = if (amount.startsWith("-")) MovementType.GASTO else MovementType.INGRESO,
        at: Instant = now,
        category: String? = null,
        description: String? = null,
    ) = FinanceTransaction(id, "u", "a", BigDecimal(amount), type, category, description, emptyList(), occurredAt = at, createdAt = at)

    // MARK: - "Tu día"

    @Test fun sumsTodayAndMonthExpensesWithoutTransfersOrInvestments() {
        val yesterday = calendar.addDays(now, -1)
        val snapshot = DayWidgetSnapshot.build(
            listOf(
                tx("1", "-4.50", category = "Comida", at = calendar.date(2026, 12, 9, 8)),
                tx("2", "-18.00", category = "Supermercado", at = calendar.date(2026, 12, 9, 12)),
                tx("3", "-100", type = MovementType.TRANSFERENCIA, at = calendar.date(2026, 12, 9, 13)),
                tx("4", "-50", type = MovementType.INVERSION, at = yesterday),
                tx("5", "-30", category = "Transporte", at = yesterday),
                tx("6", "1100", at = calendar.date(2026, 12, 1, 9)),
            ),
            now,
            calendar,
        )
        assertEquals(22.5, snapshot.todaySpent, 0.0001)
        // Hoy cuenta todos los movimientos del día (también la transferencia), como iOS.
        assertEquals(3, snapshot.todayCount)
        assertEquals(52.5, snapshot.monthSpent, 0.0001)
        assertEquals(1047.5, snapshot.monthLeft!!, 0.0001)
        assertEquals(now.toEpochMilli(), snapshot.updatedAt)
    }

    @Test fun monthLeftIsNullWithoutIncome() {
        val snapshot = DayWidgetSnapshot.build(listOf(tx("1", "-10")), now, calendar)
        assertNull(snapshot.monthLeft)
    }

    @Test fun monthLeftCanBeNegative() {
        val snapshot = DayWidgetSnapshot.build(listOf(tx("1", "100"), tx("2", "-150")), now, calendar)
        assertEquals(-50.0, snapshot.monthLeft!!, 0.0001)
    }

    @Test fun recentAreTheLastFiveWithTitleAndEmojiFallbacks() {
        val rows = (1..7).map { i -> tx("t$i", "-$i", at = calendar.date(2026, 12, i, 10), category = "Comida", description = "Compra $i") } +
            listOf(
                tx("blank", "-3", at = calendar.date(2026, 12, 9, 11), category = "Transporte", description = "   "),
                tx("nocat", "-2", type = MovementType.GASTO, at = calendar.date(2026, 12, 9, 10, 30)),
                tx("custom", "-1", at = calendar.date(2026, 12, 9, 10, 15), category = "Mi categoría"),
                tx("inc", "500", at = calendar.date(2026, 12, 9, 10, 10), description = " Salario "),
            )
        val recent = DayWidgetSnapshot.build(rows, now, calendar).recent
        assertEquals(listOf("blank", "nocat", "custom", "inc", "t7"), recent.map { it.id })
        // Sin descripción: la categoría; sin categoría: el tipo de movimiento.
        assertEquals("Transporte", recent[0].title)
        assertEquals("🚗", recent[0].emoji)
        assertEquals("Gasto", recent[1].title)
        assertEquals(MovementType.GASTO.emoji, recent[1].emoji)
        // Categoría propia: el texto tal cual y el emoji del tipo (iOS usa TransactionCategory).
        assertEquals("Mi categoría", recent[2].title)
        assertEquals(MovementType.GASTO.emoji, recent[2].emoji)
        assertEquals("Salario", recent[3].title)
        assertTrue(recent[3].isIncome)
        assertEquals(500.0, recent[3].amount, 0.0)
        assertFalse(recent[0].isIncome)
        assertEquals(3.0, recent[0].amount, 0.0)
    }

    @Test fun todayIsZeroWhenTheSnapshotIsFromAnotherDay() {
        val snapshot = DayWidgetSnapshot.build(listOf(tx("1", "-10"), tx("2", "-5")), now, calendar)
        val tomorrow = calendar.addDays(now, 1)
        assertTrue(snapshot.isFromToday(now, calendar))
        assertEquals(15.0, snapshot.todaySpent(now, calendar), 0.0)
        assertFalse(snapshot.isFromToday(tomorrow, calendar))
        assertEquals(0.0, snapshot.todaySpent(tomorrow, calendar), 0.0)
        assertEquals(0, snapshot.todayCount(tomorrow, calendar))
        // El mes no se toca: sigue siendo lo último que se supo.
        assertEquals(15.0, snapshot.monthSpent, 0.0)
    }

    // MARK: - Presupuestos

    private fun progress(id: String, category: String, limit: String, spent: String, color: String? = null) =
        BudgetProgress(Budget(id, "u", category, BudgetPeriod.MONTHLY, BigDecimal(limit), color, now, now), BigDecimal(spent))

    @Test fun budgetSnapshotUsesStoredOrPositionalColorAndRatio() {
        val snapshot = BudgetWidgetSnapshot.build(
            listOf(
                progress("1", "Comida", "250", "180"),
                progress("2", "Transporte", "80", "95"),
                progress("3", "Gatitos", "50", "0", color = "#b8c9f2"),
            ),
            now,
        )
        val (food, transport, custom) = snapshot.items
        assertEquals("#00A585", food.colorHex)
        assertEquals("🍔", food.emoji)
        assertEquals(0.72, food.ratio, 0.0001)
        assertEquals("72%", food.percentText)
        assertFalse(food.isOver)
        assertEquals("#F4A07A", transport.colorHex)
        assertTrue(transport.isOver)
        assertEquals("118%", transport.percentText)
        assertEquals(95.0, transport.spent, 0.0)
        assertEquals(80.0, transport.limitAmount, 0.0)
        // Color elegido a mano (en mayúsculas, como Color.hexString de iOS) y emoji por defecto.
        assertEquals("#B8C9F2", custom.colorHex)
        assertEquals("🛍️", custom.emoji)
        assertEquals(now.toEpochMilli(), snapshot.updatedAt)
    }

    // MARK: - Guardado

    @Test fun storeRoundTripsBothSnapshotsAsJson() {
        val kv = InMemoryKeyValueStore()
        val store = WidgetSnapshotStore(kv)
        assertNull(store.loadDay())
        assertNull(store.loadBudgets())

        store.saveDay(DayWidget.preview)
        store.saveBudgets(BudgetWidget.preview)

        assertEquals(DayWidget.preview, WidgetSnapshotStore(kv).loadDay())
        assertEquals(BudgetWidget.preview, WidgetSnapshotStore(kv).loadBudgets())
        // Mismas claves que el App Group de iOS.
        assertTrue(kv.getString(WidgetSnapshotStore.DAY_KEY)!!.contains("\"todaySpent\":24.5"))
        assertTrue(kv.getString(WidgetSnapshotStore.BUDGET_KEY)!!.contains("\"category\":\"Comida\""))
    }

    @Test fun storeIgnoresBrokenOrNewerJson() {
        val kv = InMemoryKeyValueStore()
        kv.putString(WidgetSnapshotStore.DAY_KEY, "{no es json")
        kv.putString(
            WidgetSnapshotStore.BUDGET_KEY,
            """{"items":[{"category":"Comida","emoji":"🍔","colorHex":"#00A585","spent":1,"limitAmount":2,"ratio":0.5,"nuevo":true}],"updatedAt":5,"otro":1}""",
        )
        val store = WidgetSnapshotStore(kv)
        assertNull(store.loadDay())
        assertEquals("Comida", store.loadBudgets()!!.items.single().category)
    }

    @Test fun dayJsonWithoutOptionalFieldsDecodes() {
        val kv = InMemoryKeyValueStore()
        kv.putString(WidgetSnapshotStore.DAY_KEY, """{"todaySpent":1.5,"todayCount":1,"monthSpent":9,"updatedAt":7}""")
        val snapshot = WidgetSnapshotStore(kv).loadDay()!!
        assertNull(snapshot.monthLeft)
        assertTrue(snapshot.recent.isEmpty())
    }

    @Test fun hideAmountsAndClear() {
        val kv = InMemoryKeyValueStore()
        val store = WidgetSnapshotStore(kv)
        assertFalse(store.hideAmounts)
        store.hideAmounts = true
        store.saveDay(DayWidget.preview)
        store.saveBudgets(BudgetWidget.preview)
        assertTrue(WidgetSnapshotStore(kv).hideAmounts)

        store.clear()
        assertNull(store.loadDay())
        assertNull(store.loadBudgets())
        assertFalse(store.hideAmounts)
        assertTrue(kv.keys().isEmpty())
    }

    // MARK: - Textos

    @Test fun moneyTextsFollowCountryAndEye() {
        assertEquals("$24.50", WidgetFormat.money(24.5, hideAmounts = false, country = AppCountry.PANAMA))
        assertEquals("$ 50.000", WidgetFormat.money(50000.0, hideAmounts = false, country = AppCountry.COLOMBIA))
        assertEquals("$•••", WidgetFormat.money(24.5, hideAmounts = true, country = AppCountry.PANAMA))
        assertEquals("-$12.00", WidgetFormat.money(-12.0, hideAmounts = false, country = AppCountry.PANAMA))

        val coffee = DayWidget.preview.recent[0]
        val salary = DayWidget.preview.recent[2]
        assertEquals("−$4.50", WidgetFormat.signedMoney(coffee, false, AppCountry.PANAMA))
        assertEquals("+$1,100.00", WidgetFormat.signedMoney(salary, false, AppCountry.PANAMA))
        assertEquals("+$•••", WidgetFormat.signedMoney(salary, true, AppCountry.PANAMA))

        assertEquals("1 mov.", WidgetFormat.movementCount(1))
        assertEquals("0 mov.", WidgetFormat.movementCount(0))
        assertEquals("3 mov.", WidgetFormat.movementCount(3))
    }

    @Test fun budgetItemsShownPerSize() {
        assertEquals(1, BudgetWidget.itemsToShow(BudgetWidget.SMALL))
        assertEquals(1, BudgetWidget.itemsToShow(DpSize(110.dp, 110.dp)))
        assertEquals(3, BudgetWidget.itemsToShow(BudgetWidget.MEDIUM))
        assertEquals(2, BudgetWidget.itemsToShow(DpSize(250.dp, 110.dp)))
        assertEquals(4, BudgetWidget.itemsToShow(DpSize(320.dp, 220.dp)))
    }

    @Test fun dayLayoutPerSize() {
        assertEquals(DayWidget.Layout.SMALL, DayWidget.layoutFor(DayWidget.SMALL))
        assertEquals(DayWidget.Layout.SMALL, DayWidget.layoutFor(DpSize(110.dp, 110.dp)))
        assertEquals(DayWidget.Layout.MEDIUM, DayWidget.layoutFor(DayWidget.MEDIUM))
        assertEquals(DayWidget.Layout.MEDIUM, DayWidget.layoutFor(DpSize(250.dp, 110.dp)))
        assertEquals(DayWidget.Layout.LARGE, DayWidget.layoutFor(DayWidget.LARGE))
        assertTrue(DayWidget.isCompact(DpSize(250.dp, 110.dp)))
        assertFalse(DayWidget.isCompact(DayWidget.MEDIUM))
        // Grande: hasta 5 movimientos como iOS; menos si el launcher da poco alto.
        assertEquals(5, DayWidget.recentRows(DayWidget.LARGE))
        assertEquals(4, DayWidget.recentRows(DpSize(250.dp, 250.dp)))
        assertEquals(1, DayWidget.recentRows(DpSize(250.dp, 200.dp)))
    }
}
