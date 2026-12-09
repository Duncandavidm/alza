package app.monavi.features.summary

import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.budgets.BudgetPlanContext
import app.monavi.core.budgets.BudgetRecommender
import app.monavi.core.recurring.RecurringDetector
import app.monavi.core.summary.SummaryKind
import app.monavi.core.summary.SummaryPeriod
import app.monavi.data.model.Budget
import app.monavi.data.model.BudgetUpdate
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.NewBudget
import app.monavi.features.bills.BillsViewModel
import app.monavi.features.budgets.BudgetsBackend
import app.monavi.features.budgets.BudgetsLogic
import app.monavi.features.budgets.BudgetsViewModel
import app.monavi.features.budgets.RecommendedBudgetState
import app.monavi.features.recurring.RecurringSuggestionsModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant

/** Lógica de las pantallas del grupo C (Resumen, Presupuestos, Recurrentes, Cuentas por pagar). */
class GroupCLogicTest {

    // MARK: - Resumen

    private class FakeSummaryBackend(var rows: List<FinanceTransaction>) : SummaryBackend {
        val deleted = mutableListOf<String>()
        override suspend fun transactions(userId: String) = rows
        override suspend fun accounts(userId: String) = GroupCFixtures.accounts
        override suspend fun delete(transaction: FinanceTransaction) {
            deleted += transaction.id
        }
    }

    private fun summaryViewModel(rows: List<FinanceTransaction> = GroupCFixtures.transactions) =
        SummaryViewModel(FakeSummaryBackend(rows)) { GroupCFixtures.calculator }

    @Test fun summaryLoadsSnapshotForCurrentMonth() = runBlocking {
        val vm = summaryViewModel()
        vm.refresh("u")
        val snapshot = assertNotNull(vm.snapshot).let { vm.snapshot!! }
        assertEquals("Diciembre 2026", snapshot.title)
        assertEquals(0, BigDecimal("398.85").compareTo(snapshot.total))
        assertEquals("Supermercado", snapshot.categories.first().key)
        assertEquals(2, vm.accounts.size)
        assertFalse(vm.canGoForward)
    }

    @Test fun summaryNavigatesPeriodsAndResetsOffset() = runBlocking {
        val vm = summaryViewModel()
        vm.refresh("u")
        vm.goBack()
        assertTrue(vm.canGoForward)
        assertEquals("Noviembre 2026", vm.snapshot!!.title)
        vm.updatePeriod(SummaryPeriod.WEEK)
        assertEquals(0, vm.offset)
        assertFalse(vm.canGoForward)
        vm.updateKind(SummaryKind.INCOME)
        vm.updatePeriod(SummaryPeriod.MONTH)
        assertEquals(0, BigDecimal("2500").compareTo(vm.snapshot!!.total))
    }

    @Test fun summaryFiltersByAccount() = runBlocking {
        val vm = summaryViewModel()
        vm.refresh("u")
        vm.updateAccount("acc-2")
        assertEquals(0, BigDecimal("83.90").compareTo(vm.snapshot!!.total))
    }

    @Test fun summaryDeleteRemovesAndReloads() = runBlocking {
        val backend = FakeSummaryBackend(GroupCFixtures.transactions)
        val vm = SummaryViewModel(backend) { GroupCFixtures.calculator }
        vm.refresh("u")
        val tx = GroupCFixtures.transactions.first()
        backend.rows = GroupCFixtures.transactions.drop(1)
        vm.delete(tx, "u")
        assertEquals(listOf(tx.id), backend.deleted)
        assertEquals(0, BigDecimal("312.45").compareTo(vm.snapshot!!.total))
    }

    @Test fun headlineFollowsSelection() {
        val snapshot = GroupCFixtures.calculator.snapshot(GroupCFixtures.transactions, SummaryKind.EXPENSES, SummaryPeriod.MONTH, 0, null)
        val total = SummaryLogic.headline(snapshot, SummaryChartMode.DONUT, null, null, GroupCFixtures.calculator)
        assertEquals("Gastaste", total.label)
        assertNotNull(total.delta)
        val category = SummaryLogic.headline(snapshot, SummaryChartMode.DONUT, null, "Servicios", GroupCFixtures.calculator)
        assertEquals("💡 Servicios", category.label)
        assertEquals(0, BigDecimal("120").compareTo(category.amount))
        val day = SummaryLogic.headline(snapshot, SummaryChartMode.BARS, snapshot.buckets[6].label, null, GroupCFixtures.calculator)
        assertEquals("Lunes 7 de diciembre", day.label)
        assertNull(day.delta)
    }

    @Test fun dayGroupsFilterByPinnedBar() {
        val snapshot = GroupCFixtures.calculator.snapshot(GroupCFixtures.transactions, SummaryKind.EXPENSES, SummaryPeriod.MONTH, 0, null)
        val all = SummaryLogic.dayGroups(snapshot, null, GroupCFixtures.calendar)
        // La cena del 4 a las 02:00 UTC cae el 3 en Panamá: seis días con gastos.
        assertEquals(6, all.size)
        val pinned = SummaryLogic.dayGroups(snapshot, snapshot.buckets[6].label, GroupCFixtures.calendar)
        assertEquals(1, pinned.size)
        assertEquals(2, pinned[0].transactions.size)
        assertEquals(0, BigDecimal("98.90").compareTo(pinned[0].total))
    }

    @Test fun axisTicksAndCompactNumbers() {
        assertEquals(listOf(0.0, 50.0, 100.0, 150.0), SummaryLogic.yTicks(120.0))
        assertEquals(listOf(0.0), SummaryLogic.yTicks(0.0))
        assertEquals("850", SummaryLogic.compact(850.0))
        assertEquals("1.5 mil", SummaryLogic.compact(1500.0))
        assertEquals("2 M", SummaryLogic.compact(2_000_000.0))
        assertEquals("$1,250", SummaryLogic.money(BigDecimal("1250.40")))
        assertEquals("$98.90", SummaryLogic.money(BigDecimal("98.9")))
    }

    @Test fun categoryKeyMapsAngleValue() {
        val snapshot = GroupCFixtures.calculator.snapshot(GroupCFixtures.transactions, SummaryKind.EXPENSES, SummaryPeriod.MONTH, 0, null)
        assertEquals("Supermercado", SummaryLogic.categoryKey(snapshot.categories, 10.0))
        assertEquals("Servicios", SummaryLogic.categoryKey(snapshot.categories, 200.0))
    }

    // MARK: - Presupuestos

    private class FakeBudgetsBackend(var within: Boolean? = true) : BudgetsBackend {
        var created = 0
        override suspend fun progress(userId: String) = GroupCData.progresses
        override suspend fun add(new: NewBudget): Budget {
            created += 1
            return GroupCData.budget("new-$created", new.category, new.limitAmount.toPlainString(), new.period)
        }
        override suspend fun delete(budgetId: String) = Unit
        override suspend fun update(budgetId: String, update: BudgetUpdate): Budget {
            val old = GroupCData.progresses.first { it.id == budgetId }.budget
            return old.copy(limitAmount = update.limitAmount, color = update.color ?: old.color)
        }
        override suspend fun averageMonthlySpent(budget: Budget, userId: String) = BigDecimal("100")
        override suspend fun lastMonthWithinAllBudgets(budgets: List<Budget>, userId: String, now: Instant) = within
        override suspend fun plan(userId: String, savedIncome: BigDecimal?) =
            GroupCData.plan.copy(income = savedIncome ?: GroupCData.plan.income)
    }

    @Test fun planSummaryAddsCommittedPayments() {
        val summary = BudgetsLogic.planSummary(GroupCData.progresses, GroupCData.plan, "u")
        assertEquals(listOf(BudgetRecommender.Group.BASICS, BudgetRecommender.Group.LUXURIES, BudgetRecommender.Group.EDUCATION), summary.rows.map { it.group })
        val basics = summary.rows[0]
        // Supermercado 300 + Transporte semanal 40*52/12 + Vivienda 650 + Servicios 120 + mínimos 80.
        assertEquals(0, BigDecimal("1323.33").compareTo(basics.total.setScale(2, java.math.RoundingMode.HALF_UP)))
        assertTrue(basics.isOver)
        assertEquals(0, BigDecimal("1200").compareTo(basics.cap))
        assertEquals(0, BigDecimal("95").compareTo(summary.rows[1].total))
        assertTrue(summary.showsBalanceButton)
        assertEquals("¡Bien! Llegas al 20 % recomendado. Apártalo apenas te paguen.", summary.savingsDetail)
    }

    @Test fun planSummaryIgnoresOtherUsersBudgets() {
        val summary = BudgetsLogic.planSummary(GroupCData.progresses, GroupCData.plan, "otro")
        assertEquals(0, BigDecimal("850").compareTo(summary.rows[0].total))
        assertEquals(0, BigDecimal("1150").compareTo(summary.toSave))
    }

    @Test fun recommendedWeeklyRoundsDown() {
        val monthly = BudgetsLogic.recommended("Ropa", app.monavi.data.model.BudgetPeriod.MONTHLY, GroupCData.plan, emptyList())
        val weekly = BudgetsLogic.recommended("Ropa", app.monavi.data.model.BudgetPeriod.WEEKLY, GroupCData.plan, emptyList())
        assertNotNull(monthly)
        assertNotNull(weekly)
        assertTrue(weekly!! <= monthly!!.multiply(BigDecimal(12)).divide(BigDecimal(52), java.math.MathContext.DECIMAL128))
        assertNull(BudgetsLogic.recommended("Ingreso", app.monavi.data.model.BudgetPeriod.MONTHLY, GroupCData.plan, emptyList()))
    }

    @Test fun budgetsViewModelUpdatesProgresses() = runBlocking {
        val vm = BudgetsViewModel(FakeBudgetsBackend(), InMemoryKeyValueStore())
        vm.refresh("u")
        assertEquals(4, vm.progresses.size)
        vm.addBudget(NewBudget("u", "Ropa", app.monavi.data.model.BudgetPeriod.MONTHLY, BigDecimal("40")))
        assertEquals(5, vm.progresses.size)
        assertEquals(0, BigDecimal.ZERO.compareTo(vm.progresses.last().spent))
        vm.updateBudget(vm.progresses[0].budget, BigDecimal("280"), "#F4A07A")
        assertEquals(0, BigDecimal("280").compareTo(vm.progresses[0].budget.limitAmount))
        assertEquals(0, BigDecimal("150.70").compareTo(vm.progresses[0].spent))
        vm.deleteBudget(vm.progresses[1].budget)
        assertEquals(4, vm.progresses.size)
    }

    @Test fun planUsesSavedIncome() = runBlocking {
        val store = InMemoryKeyValueStore()
        BudgetPlanContext.saveIncome(BigDecimal("2500"), "abc-def", store)
        assertEquals("2500", store.getString("monavi.budgetPlanIncome.ABC-DEF"))
        val vm = BudgetsViewModel(FakeBudgetsBackend(), store)
        vm.loadPlan("abc-def")
        assertEquals(0, BigDecimal("2500").compareTo(vm.plan.income))
        vm.loadPlan("abc-def", preferSaved = false)
        assertEquals(0, BigDecimal("2000").compareTo(vm.plan.income))
    }

    @Test fun celebratesOncePerMonthInFirstTenDays() = runBlocking {
        val store = InMemoryKeyValueStore()
        val vm = BudgetsViewModel(FakeBudgetsBackend(within = true), store)
        vm.load(GroupCData.progresses)
        val day5 = Instant.parse("2026-12-05T15:00:00Z")
        val event = vm.celebrateLastMonthIfWithinBudget("u", day5, GroupCFixtures.zone)
        assertNotNull(event)
        assertEquals("¡Mes cumplido!", event!!.title)
        assertEquals("Cerraste noviembre dentro de todos tus presupuestos. ¡Así se hace!", event.message)
        assertEquals(true, store.getBoolean("monavi.celebrated.budgetMonth.2026-11"))
        assertNull(vm.celebrateLastMonthIfWithinBudget("u", day5, GroupCFixtures.zone))
        assertNull(vm.celebrateLastMonthIfWithinBudget("u", Instant.parse("2027-01-12T15:00:00Z"), GroupCFixtures.zone))
    }

    @Test fun overBudgetMonthIsRememberedWithoutParty() = runBlocking {
        val store = InMemoryKeyValueStore()
        val vm = BudgetsViewModel(FakeBudgetsBackend(within = false), store)
        assertNull(vm.celebrateLastMonthIfWithinBudget("u", Instant.parse("2026-12-03T15:00:00Z"), GroupCFixtures.zone))
        assertEquals(true, store.getBoolean("monavi.celebrated.budgetMonth.2026-11"))
    }

    @Test fun recommendedStateTracksEditsAndConflicts() {
        val state = RecommendedBudgetState(BigDecimal(5))
        state.apply(GroupCData.plan)
        assertFalse(state.isLoading)
        assertEquals("2000", state.incomeText)
        assertTrue(state.lines.isNotEmpty())
        assertTrue(state.included.all { id -> state.lines.first { it.id == id }.amount.signum() > 0 })
        val savingsBefore = state.total(BudgetRecommender.Group.SAVINGS)
        // Bajar Supermercado 20 lo pasa al ahorro.
        val groceries = state.lines.first { it.id == "Supermercado" }
        state.amountTexts["Supermercado"] = groceries.amount.subtract(BigDecimal(20)).toPlainString()
        assertEquals(0, savingsBefore.add(BigDecimal(20)).compareTo(state.total(BudgetRecommender.Group.SAVINGS)))
        // Los presupuestos mensuales que ya existen con otro monto chocan.
        val conflicts = state.conflicts(GroupCData.progresses, "u")
        assertEquals(listOf("Supermercado", "Comida", "Salir"), conflicts.map { it.id })
        assertTrue(state.replaceMessage(GroupCData.progresses, "u").startsWith("Supermercado: $300.00 → $"))
        assertEquals(setOf("Transporte"), state.weeklyCategories(GroupCData.progresses, "u"))
        state.toggle("Supermercado")
        assertEquals(listOf("Comida", "Salir"), state.conflicts(GroupCData.progresses, "u").map { it.id })
        state.updateIncome("")
        assertTrue(state.lines.isEmpty())
    }

    @Test fun tightPlanOffersBalancePlan() {
        val state = RecommendedBudgetState(BigDecimal(5))
        state.apply(GroupCData.tightPlan)
        assertNotNull(state.balancePlan)
        assertNull(RecommendedBudgetState(BigDecimal(5)).also { it.apply(GroupCData.plan.copy(income = BigDecimal("6000"))) }.balancePlan)
    }

    // MARK: - Cuentas por pagar y recurrentes

    @Test fun pendingBillsSortedByDueDate() {
        val paid = GroupCData.bill("bl9", "Agua", "20", "2026-12-01", app.monavi.data.model.BillPriority.BAJA)
            .copy(status = app.monavi.data.model.BillStatus.PAGADA)
        val pending = BillsViewModel.pendingOf(GroupCData.bills + paid)
        assertEquals(listOf("Internet", "Recibo de luz", "Seguro del carro"), pending.map { it.name })
    }

    @Test fun dismissedSuggestionsUseIosKeyAndKeepLast200() {
        val store = InMemoryKeyValueStore()
        assertEquals("monavi.recurringSuggestions.dismissed.ABC", RecurringSuggestionsModel.dismissedKey("abc"))
        repeat(205) { RecurringSuggestionsModel.markDismissed(store, "k$it", "abc") }
        RecurringSuggestionsModel.markDismissed(store, "k204", "abc")
        val list = RecurringSuggestionsModel.dismissed(store, "abc")
        assertEquals(200, list.size)
        assertEquals("k5", list.first())
        assertEquals("k204", list.last())
    }

    @Test fun suggestionsModelDismissRemovesSuggestion() {
        val store = InMemoryKeyValueStore()
        val model = RecurringSuggestionsModel(store = store)
        val suggestion = RecurringDetector.Suggestion("luz", "Luz", BigDecimal("60"), 12, "acc-1", "Servicios", "octubre y noviembre", "el 12 de octubre y el 13 de noviembre", Instant.parse("2026-11-13T15:00:00Z"), false)
        model.dismiss(suggestion, "u")
        assertEquals(listOf("luz"), RecurringSuggestionsModel.dismissed(store, "u"))
    }

}
