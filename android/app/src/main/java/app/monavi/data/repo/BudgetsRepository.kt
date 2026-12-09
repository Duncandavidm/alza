package app.monavi.data.repo

import app.monavi.data.model.Budget
import app.monavi.data.model.BudgetPeriod
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.BudgetUpdate
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.NewBudget
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import java.math.BigDecimal
import java.math.MathContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Features/Budgets/BudgetsViewModel.swift (+ Onboarding, Levels,
 * FinancialPlanView). El widget de presupuestos y la celebracion de "mes
 * cumplido" de iOS quedan para quien llama; aqui solo los datos.
 */
object BudgetsRepository {
    private const val TABLE = "budgets"

    suspend fun fetchAll(userId: String): List<Budget> =
        db.from(TABLE).select {
            filter { eq("user_id", userId) }
            order("created_at", Order.ASCENDING)
        }.decodeList()

    /** LevelsViewModel: sin orden. */
    suspend fun fetchAllUnordered(userId: String): List<Budget> =
        db.from(TABLE).select { filter { eq("user_id", userId) } }.decodeList()

    /** FinancialPlanView: solo ids. */
    suspend fun fetchIds(userId: String): List<AccountsRepository.IdRow> =
        db.from(TABLE).select(Columns.list("id")) { filter { eq("user_id", userId) } }.decodeList()

    /** Lo que se lleva gastado en el periodo actual de cada presupuesto. */
    suspend fun fetchProgress(
        userId: String,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): List<BudgetProgress> =
        fetchAll(userId).map { BudgetProgress(it, spent(it, userId, now, zone, locale)) }

    /** Suma de |monto| de las salidas de esa categoria dentro del periodo actual. */
    suspend fun spent(
        budget: Budget,
        userId: String,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): BigDecimal {
        val (start, end) = budget.period.currentRange(now, zone, locale)
        val rows = db.from("transactions").select {
            filter {
                eq("user_id", userId)
                eq("category", budget.category)
                gte("occurred_at", filterDate(start))
                lt("occurred_at", filterDate(end))
            }
        }.decodeList<FinanceTransaction>()
        return rows.filter { it.amount.signum() < 0 }.fold(BigDecimal.ZERO) { acc, t -> acc + t.amount.abs() }
    }

    /**
     * celebrateLastMonthIfWithinBudget: true si el mes pasado quedo dentro
     * de TODOS los presupuestos mensuales que ya existian todo ese mes;
     * null si no aplica (despues del dia 10 o sin presupuestos). Recordar
     * "ya se celebro" y mostrar la fiesta queda en la pantalla.
     */
    suspend fun lastMonthWithinAllBudgets(
        budgets: List<Budget>,
        userId: String,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean? {
        val today = now.atZone(zone)
        if (today.dayOfMonth > 10) return null
        val thisMonthStart = today.toLocalDate().withDayOfMonth(1).atStartOfDay(zone)
        val lastMonthStart = thisMonthStart.minusMonths(1)
        val eligible = budgets.filter {
            it.userId == userId && it.period == BudgetPeriod.MONTHLY && !it.createdAt.isAfter(lastMonthStart.toInstant())
        }
        if (eligible.isEmpty()) return null
        val rows = db.from("transactions").select {
            filter {
                eq("user_id", userId)
                gte("occurred_at", filterDate(lastMonthStart.toInstant()))
                lt("occurred_at", filterDate(thisMonthStart.toInstant()))
            }
        }.decodeList<FinanceTransaction>()
        return eligible.all { budget ->
            val spent = rows.filter { it.amount.signum() < 0 && it.category == budget.category }
                .fold(BigDecimal.ZERO) { acc, t -> acc + t.amount.abs() }
            spent <= budget.limitAmount
        }
    }

    /** Promedio de gasto de los ultimos 3 meses ya cerrados (sin el mes en curso). */
    suspend fun averageMonthlySpent(budget: Budget, userId: String, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): BigDecimal {
        val startOfThisMonth: ZonedDateTime = now.atZone(zone).toLocalDate().withDayOfMonth(1).atStartOfDay(zone)
        val start = startOfThisMonth.minusMonths(3)
        val rows = db.from("transactions").select {
            filter {
                eq("user_id", userId)
                eq("category", budget.category)
                gte("occurred_at", filterDate(start.toInstant()))
                lt("occurred_at", filterDate(startOfThisMonth.toInstant()))
            }
        }.decodeList<FinanceTransaction>()
        val total = rows.filter { it.amount.signum() < 0 }.fold(BigDecimal.ZERO) { acc, t -> acc + t.amount.abs() }
        return total.divide(BigDecimal(3), MathContext.DECIMAL128)
    }

    suspend fun add(new: NewBudget): Budget =
        db.from(TABLE).insert(new) {
            select()
            single()
        }.decodeAs()

    /** OnboardingViewModel: inserta sin pedir la fila de vuelta. */
    suspend fun insert(new: NewBudget) {
        db.from(TABLE).insert(new)
    }

    suspend fun delete(budgetId: String) {
        db.from(TABLE).delete { filter { eq("id", budgetId) } }
    }

    suspend fun update(budgetId: String, update: BudgetUpdate): Budget =
        db.from(TABLE).update(update) {
            filter { eq("id", budgetId) }
            select()
            single()
        }.decodeAs()
}
