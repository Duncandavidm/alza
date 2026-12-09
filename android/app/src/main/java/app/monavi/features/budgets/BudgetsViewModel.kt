package app.monavi.features.budgets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.AppCountry
import app.monavi.core.KeyValueStore
import app.monavi.core.L
import app.monavi.core.MonAviStores
import app.monavi.core.SpanishDates
import app.monavi.core.budgets.BudgetAdvisor
import app.monavi.core.budgets.BudgetPlanContext
import app.monavi.core.budgets.BudgetRecommender
import app.monavi.core.sumDecimal
import app.monavi.core.dividedBy
import app.monavi.data.model.Budget
import app.monavi.data.model.BudgetPeriod
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.BudgetUpdate
import app.monavi.data.model.NewBudget
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.BudgetsRepository
import app.monavi.data.repo.DebtsRepository
import app.monavi.data.repo.RecurringRepository
import app.monavi.data.repo.TransactionsRepository
import app.monavi.ui.components.CelebrationEvent
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// Port de MonAvi/Features/Budgets/BudgetsViewModel.swift y BudgetPlanContext.load.

/** Lo que la pantalla le pide a la base (falso en pruebas). */
interface BudgetsBackend {
    suspend fun progress(userId: String): List<BudgetProgress>
    suspend fun add(new: NewBudget): Budget
    suspend fun delete(budgetId: String)
    suspend fun update(budgetId: String, update: BudgetUpdate): Budget
    suspend fun averageMonthlySpent(budget: Budget, userId: String): BigDecimal
    suspend fun lastMonthWithinAllBudgets(budgets: List<Budget>, userId: String, now: Instant): Boolean?
    /** `BudgetPlanContext.load(userId:preferSaved:)`. */
    suspend fun plan(userId: String, savedIncome: BigDecimal?): BudgetPlanContext

    object Supabase : BudgetsBackend {
        override suspend fun progress(userId: String) = BudgetsRepository.fetchProgress(userId)
        override suspend fun add(new: NewBudget) = BudgetsRepository.add(new)
        override suspend fun delete(budgetId: String) = BudgetsRepository.delete(budgetId)
        override suspend fun update(budgetId: String, update: BudgetUpdate) = BudgetsRepository.update(budgetId, update)
        override suspend fun averageMonthlySpent(budget: Budget, userId: String) = BudgetsRepository.averageMonthlySpent(budget, userId)
        override suspend fun lastMonthWithinAllBudgets(budgets: List<Budget>, userId: String, now: Instant) =
            BudgetsRepository.lastMonthWithinAllBudgets(budgets, userId, now)

        override suspend fun plan(userId: String, savedIncome: BigDecimal?): BudgetPlanContext {
            val since = Instant.now().minus(92, ChronoUnit.DAYS)
            val recurring = runCatching { RecurringRepository.fetchAllUnordered(userId) }.getOrDefault(emptyList())
            val debts = runCatching { DebtsRepository.fetchAllUnordered(userId) }.getOrDefault(emptyList())
            val accounts = runCatching { AccountsRepository.fetchAllUnordered(userId) }.getOrDefault(emptyList())
            val transactions = runCatching { TransactionsRepository.fetchSince(userId, since, limit = 3000) }.getOrDefault(emptyList())
            return BudgetPlanContext.build(recurring, debts, accounts, transactions, savedIncome)
        }
    }
}

class BudgetsViewModel(
    private val backend: BudgetsBackend = BudgetsBackend.Supabase,
    /** UserDefaults: el ingreso confirmado y "ya se celebró". */
    var store: KeyValueStore = MonAviStores.standard,
) {
    var progresses by mutableStateOf<List<BudgetProgress>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
    /** Ingreso, pagos fijos y mínimos de deudas para el recomendado y sus consejos (1.1.2). */
    var plan by mutableStateOf(BudgetPlanContext.empty)

    /** Para pruebas y capturas. */
    fun load(progresses: List<BudgetProgress>, plan: BudgetPlanContext = BudgetPlanContext.empty) {
        this.progresses = progresses
        this.plan = plan
    }

    suspend fun loadPlan(userId: String, preferSaved: Boolean = true) {
        plan = loadPlanContext(userId, preferSaved)
    }

    suspend fun loadPlanContext(userId: String, preferSaved: Boolean = true): BudgetPlanContext {
        val saved = if (preferSaved) BudgetPlanContext.savedIncome(userId, store) else null
        return backend.plan(userId, saved)
    }

    suspend fun refresh(userId: String) {
        isLoading = true
        try {
            progresses = backend.progress(userId)
            WidgetRefresher.refresh(progresses)
        } catch (e: Exception) {
            errorMessage = L("No se pudieron cargar tus presupuestos: %@", e.localizedMessage ?: e.toString())
        } finally {
            isLoading = false
        }
    }

    suspend fun addBudget(new: NewBudget) {
        val created = backend.add(new)
        progresses = progresses + BudgetProgress(created, BigDecimal.ZERO)
        WidgetRefresher.refresh(progresses)
    }

    suspend fun deleteBudget(budget: Budget) {
        backend.delete(budget.id)
        progresses = progresses.filterNot { it.id == budget.id }
        WidgetRefresher.refresh(progresses)
    }

    /** Edita límite y/o color desde BudgetDetailSheet (categoría y periodo no se tocan). */
    suspend fun updateBudget(budget: Budget, limitAmount: BigDecimal, color: String?) {
        val updated = backend.update(budget.id, BudgetUpdate(limitAmount, color))
        progresses = progresses.map { if (it.id == budget.id) BudgetProgress(updated, it.spent) else it }
        WidgetRefresher.refresh(progresses)
    }

    suspend fun averageMonthlySpent(budget: Budget, userId: String): BigDecimal = backend.averageMonthlySpent(budget, userId)

    /**
     * Los primeros 10 días del mes, una sola vez: si el mes pasado quedó dentro de TODOS sus
     * presupuestos mensuales, devuelve la fiesta (la pantalla Hoy la muestra con CelebrationOverlay).
     */
    suspend fun celebrateLastMonthIfWithinBudget(
        userId: String,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): CelebrationEvent? {
        val today = now.atZone(zone).toLocalDate()
        if (today.dayOfMonth > 10) return null
        val lastMonth = today.withDayOfMonth(1).minusMonths(1)
        val key = "monavi.celebrated.budgetMonth.${lastMonth.year}-${lastMonth.monthValue}"
        if (store.getBoolean(key) == true) return null
        val within = try {
            backend.lastMonthWithinAllBudgets(progresses.map { it.budget }, userId, now) ?: return null
        } catch (e: Exception) {
            return null // Sin conexión: se intenta en la próxima apertura.
        }
        store.putBoolean(key, true)
        if (!within) return null
        val monthName = SpanishDates.monthName(lastMonth.monthValue)
        return CelebrationEvent(
            emoji = "🎯",
            title = L("¡Mes cumplido!"),
            message = L("Cerraste %@ dentro de todos tus presupuestos. ¡Así se hace!", monthName),
        )
    }
}

/** Cálculos puros de la pantalla de Presupuestos (sin red ni UI). */
object BudgetsLogic {
    data class GroupRow(val group: BudgetRecommender.Group, val total: BigDecimal, val cap: BigDecimal) {
        val isOver: Boolean get() = total > cap
        val ratio: Float get() = if (cap.signum() > 0) minOf(total.toDouble() / cap.toDouble(), 1.0).toFloat() else 0f
    }

    data class PlanSummary(
        val rows: List<GroupRow>,
        val toSave: BigDecimal,
        val goal: BigDecimal,
        /** «Ver mi plan para equilibrarme» (1.1.3). */
        val showsBalanceButton: Boolean,
    ) {
        val savingsTitle: String get() = L("Para ahorrar e invertir: %@ al mes", appMoney(toSave.max(BigDecimal.ZERO)))
        val savingsDetail: String
            get() = if (toSave >= goal) {
                L("¡Bien! Llegas al 20 % recomendado. Apártalo apenas te paguen.")
            } else {
                L("Lo ideal es %@ (20 %%). Baja algún presupuesto de lujos para acercarte.", appMoney(goal))
            }
    }

    /** «Tu reparto»: lo presupuestado por grupo frente a lo recomendado. */
    fun planSummary(progresses: List<BudgetProgress>, plan: BudgetPlanContext, userId: String?): PlanSummary {
        val income = plan.income
        val budgets = progresses.map { it.budget }.filter { it.userId == userId }
        val committed = BudgetAdvisor.committed(plan, budgets.map { it.category }.toSet())
        fun groupTotal(group: BudgetRecommender.Group): BigDecimal =
            budgets.filter { BudgetRecommender.group(it.category) == group }.map { BudgetAdvisor.monthly(it) }.sumDecimal() +
                (committed[group] ?: BigDecimal.ZERO)
        val rows = listOf(BudgetRecommender.Group.BASICS, BudgetRecommender.Group.LUXURIES, BudgetRecommender.Group.EDUCATION)
            .map { GroupRow(it, groupTotal(it), BudgetRecommender.cap(it, income)) }
        val budgeted = budgets.filter { BudgetRecommender.group(it.category) != null }.map { BudgetAdvisor.monthly(it) }.sumDecimal() +
            committed.values.toList().sumDecimal()
        val toSave = income - budgeted
        val goal = BudgetRecommender.cap(BudgetRecommender.Group.SAVINGS, income)
        val basicsTotal = groupTotal(BudgetRecommender.Group.BASICS)
        return PlanSummary(
            rows = rows,
            toSave = toSave,
            goal = goal,
            showsBalanceButton = toSave.signum() < 0 || basicsTotal > BudgetRecommender.cap(BudgetRecommender.Group.BASICS, income),
        )
    }

    /** AddBudgetView.recommended: monto recomendado para la categoría, en el periodo elegido. */
    fun recommended(category: String, period: BudgetPeriod, plan: BudgetPlanContext, existing: List<Budget>): BigDecimal? {
        val monthly = BudgetAdvisor.recommendedMonthly(category, plan, existing) ?: return null
        // Semanal: hacia abajo, para que «Usar» no pase del límite del grupo.
        return if (period == BudgetPeriod.WEEKLY) {
            BudgetAdvisor.round((monthly * BigDecimal(12)).dividedBy(52), RoundingMode.DOWN)
        } else {
            monthly
        }
    }

    fun parseAmount(text: String): BigDecimal? = AppCountry.parseAmount(text)
}
