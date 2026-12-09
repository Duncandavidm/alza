package app.monavi.core.levels

import app.monavi.core.L
import app.monavi.core.MonAviCalendar
import app.monavi.core.sumDecimal
import app.monavi.data.model.Budget
import app.monavi.data.model.BudgetPeriod
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.SavingsContribution
import app.monavi.data.model.SavingsGoal
import java.math.BigDecimal
import java.time.Instant

// Port de MonAvi/Features/Levels/HabitEngine.swift

/**
 * Niveles e insignias: puntos por habitos financieros medibles con los datos
 * del propio usuario. Los puntos que cuentan los calcula el SERVIDOR con
 * estas mismas reglas; este calculo local da el desglose estimado, las
 * insignias y el respaldo. Reglas anti-trampa: constancia (no montos), dias
 * anotados por `created_at`, aportes respaldados por el sobrante del mes y
 * maduros a los 30 dias, presupuestos solo con meses realmente anotados, y
 * tope de 400 puntos por mes.
 */
data class HabitEngine(
    val calendar: MonAviCalendar = MonAviCalendar.current,
    val now: Instant = Instant.now(),
) {
    object Rules {
        const val xpPerLoggedDay = 5
        const val xpPerSavingsWeek = 25
        const val xpPerMonthlyBudgetMet = 30
        const val xpPerWeeklyBudgetMet = 10
        const val monthlyXPCap = 400
        const val maturationDays = 30
        const val minLoggedDaysForMonthlyBudget = 10
        const val minLoggedDaysForWeeklyBudget = 3
    }

    data class Input(
        val transactions: List<FinanceTransaction>,
        val budgets: List<Budget>,
        val goals: List<SavingsGoal>,
        val contributions: List<SavingsContribution>,
        /** Fechas de facturas DGI confirmadas: solo para las insignias (no dan puntos). */
        val verifiedReceiptDates: List<Instant> = emptyList(),
    )

    enum class XPSource(val raw: String) {
        LOGGING("logging"), SAVINGS("savings"), BUDGETS("budgets");

        val id: String get() = raw

        val title: String
            get() = when (this) {
                LOGGING -> L("Anotar tus movimientos")
                SAVINGS -> L("Ahorro constante")
                BUDGETS -> L("Presupuestos cumplidos")
            }

        val emoji: String
            get() = when (this) {
                LOGGING -> "📝"
                SAVINGS -> "🐷"
                BUDGETS -> "✅"
            }

        val rule: String
            get() = when (this) {
                LOGGING -> L("+%@ puntos por cada día que anotas algo", "${Rules.xpPerLoggedDay}")
                SAVINGS -> L("+%@ puntos por cada semana con un aporte que madura (30 días sin retirar)", "${Rules.xpPerSavingsWeek}")
                BUDGETS -> L("+%@ puntos por mes (+%@ por semana) sin pasarte de un presupuesto", "${Rules.xpPerMonthlyBudgetMet}", "${Rules.xpPerWeeklyBudgetMet}")
            }
    }

    sealed class ContributionStatus {
        /** Ya pasaron 30 dias sin retiros: cuenta para tu nivel. */
        data object Matured : ContributionStatus()
        /** Esperando sus 30 dias. */
        data class Maturing(val on: Instant) : ContributionStatus()
        /** Hubo un retiro de esa meta antes de los 30 dias. */
        data object Broken : ContributionStatus()
        /** No cuadra con lo que registraste ese mes (ingresos - gastos). */
        data object Unbacked : ContributionStatus()
    }

    data class ContributionReview(val contribution: SavingsContribution, val status: ContributionStatus) {
        val id: String get() = contribution.id
    }

    data class Progress(
        val totalXP: Int,
        val xpThisMonth: Int,
        val xpBySource: Map<XPSource, Int>,
        val level: HabitLevel,
        val currentStreak: Int,
        val bestStreak: Int,
        val badges: List<HabitBadge>,
        /** Aportes positivos, del mas reciente al mas antiguo. */
        val contributionReviews: List<ContributionReview>,
        /** true si los totales vienen del servidor; false si son el calculo local. */
        val isFromServer: Boolean = false,
    ) {
        val earnedBadges: List<HabitBadge> get() = badges.filter { it.isEarned }

        /** Mismo progreso con el total (y lo del mes) que calculo el servidor. */
        fun withServerTotals(totalXP: Int, xpThisMonth: Int?): Progress {
            val total = maxOf(0, totalXP)
            return copy(
                totalXP = total,
                xpThisMonth = minOf(Rules.monthlyXPCap, maxOf(0, xpThisMonth ?: this.xpThisMonth)),
                level = HabitLevel.level(total),
                isFromServer = true,
            )
        }
    }

    private data class XPEvent(val date: Instant, val xp: Int, val source: XPSource)

    private enum class Span { DAY, WEEK_OF_YEAR, MONTH }

    // MARK: - Calculo

    fun progress(input: Input): Progress {
        val loggedDays = input.transactions.map { calendar.startOfDay(it.createdAt) }.toSet()
        val reviews = reviewContributions(input)
        val budgetPeriodsMet = metBudgetPeriods(input, loggedDays)

        val events = loggedDays.map { XPEvent(it, Rules.xpPerLoggedDay, XPSource.LOGGING) }.toMutableList()
        val savingsWeeks = maturedSavingsWeeks(reviews)
        events += savingsWeeks.map { XPEvent(it.maturedOn, Rules.xpPerSavingsWeek, XPSource.SAVINGS) }
        events += budgetPeriodsMet.map {
            XPEvent(it.end, if (it.period == BudgetPeriod.MONTHLY) Rules.xpPerMonthlyBudgetMet else Rules.xpPerWeeklyBudgetMet, XPSource.BUDGETS)
        }

        val (total, bySource, thisMonth) = applyMonthlyCap(events)
        val (current, best) = streaks(loggedDays)

        val badges = makeBadges(input, loggedDays, best, savingsWeeks.map { it.weekStart }, reviews, budgetPeriodsMet)

        return Progress(
            totalXP = total,
            xpThisMonth = thisMonth,
            xpBySource = bySource,
            level = HabitLevel.level(total),
            currentStreak = current,
            bestStreak = best,
            badges = badges,
            contributionReviews = reviews.filter { it.contribution.amount.signum() > 0 }.sortedByDescending { it.contribution.createdAt },
        )
    }

    /** Suma la XP mes por mes sin pasar del tope mensual (los eventos mas antiguos entran primero). */
    private fun applyMonthlyCap(events: List<XPEvent>): Triple<Int, Map<XPSource, Int>, Int> {
        val byMonth = events.groupBy { startOf(Span.MONTH, it.date) }
        val currentMonth = startOf(Span.MONTH, now)
        var total = 0
        var thisMonth = 0
        val bySource = LinkedHashMap<XPSource, Int>()
        for ((month, monthEvents) in byMonth) {
            var monthTotal = 0
            for (event in monthEvents.sortedBy { it.date }) {
                val granted = minOf(event.xp, Rules.monthlyXPCap - monthTotal)
                if (granted <= 0) break
                monthTotal += granted
                bySource[event.source] = (bySource[event.source] ?: 0) + granted
            }
            total += monthTotal
            if (month == currentMonth) thisMonth = monthTotal
        }
        return Triple(total, bySource, thisMonth)
    }

    // MARK: Racha

    /** Racha actual (terminando hoy, o ayer si hoy no anota nada) y la mejor historica. */
    fun streaks(loggedDays: Set<Instant>): Pair<Int, Int> {
        val today = calendar.startOfDay(now)
        var current = 0
        var cursor = if (today in loggedDays) today else addDays(-1, today)
        while (cursor in loggedDays) {
            current += 1
            cursor = addDays(-1, cursor)
        }

        var best = 0
        var run = 0
        var previous: Instant? = null
        for (day in loggedDays.sorted()) {
            run = if (previous != null && addDays(1, previous) == day) run + 1 else 1
            best = maxOf(best, run)
            previous = day
        }
        return current to maxOf(best, current)
    }

    // MARK: Ahorro

    fun reviewContributions(input: Input): List<ContributionReview> {
        val sorted = input.contributions.sortedBy { it.createdAt }
        val backed = backedContributionIDs(sorted, input.transactions)

        return sorted.map { contribution ->
            if (contribution.amount.signum() <= 0) return@map ContributionReview(contribution, ContributionStatus.Broken)
            if (contribution.id !in backed) return@map ContributionReview(contribution, ContributionStatus.Unbacked)

            val maturesOn = addDays(Rules.maturationDays, contribution.createdAt)
            val withdrewBeforeMaturing = sorted.any { other ->
                other.goalId == contribution.goalId && other.amount.signum() < 0 &&
                    other.createdAt > contribution.createdAt && other.createdAt <= maturesOn
            }
            if (withdrewBeforeMaturing) return@map ContributionReview(contribution, ContributionStatus.Broken)
            ContributionReview(
                contribution,
                if (maturesOn <= now) ContributionStatus.Matured else ContributionStatus.Maturing(maturesOn),
            )
        }
    }

    /** Respaldado si, sumado a los aportes anteriores del mes, no pasa del sobrante registrado ese mes. */
    private fun backedContributionIDs(contributions: List<SavingsContribution>, transactions: List<FinanceTransaction>): Set<String> {
        val surplusByMonth = HashMap<Instant, BigDecimal>()
        for (transaction in transactions) {
            val month = startOf(Span.MONTH, transaction.occurredAt)
            when (transaction.movementType) {
                MovementType.INGRESO -> surplusByMonth[month] = (surplusByMonth[month] ?: BigDecimal.ZERO) + transaction.amount.abs()
                MovementType.GASTO, MovementType.PAGO_PROVEEDOR ->
                    surplusByMonth[month] = (surplusByMonth[month] ?: BigDecimal.ZERO) - transaction.amount.abs()
                else -> Unit
            }
        }

        val usedByMonth = HashMap<Instant, BigDecimal>()
        val backed = HashSet<String>()
        for (contribution in contributions) {
            if (contribution.amount.signum() <= 0) continue
            val month = startOf(Span.MONTH, contribution.createdAt)
            val allowance = maxOf(BigDecimal.ZERO, surplusByMonth[month] ?: BigDecimal.ZERO)
            val used = usedByMonth[month] ?: BigDecimal.ZERO
            if (used + contribution.amount <= allowance) {
                usedByMonth[month] = used + contribution.amount
                backed.add(contribution.id)
            }
        }
        return backed
    }

    private data class SavingsWeek(val weekStart: Instant, val maturedOn: Instant)

    /** Semanas (por la fecha del aporte) con al menos un aporte maduro. */
    private fun maturedSavingsWeeks(reviews: List<ContributionReview>): List<SavingsWeek> {
        val byWeek = HashMap<Instant, Instant>()
        for (review in reviews) {
            if (review.status != ContributionStatus.Matured) continue
            val week = startOf(Span.WEEK_OF_YEAR, review.contribution.createdAt)
            val maturedOn = addDays(Rules.maturationDays, review.contribution.createdAt)
            byWeek[week] = minOf(byWeek[week] ?: maturedOn, maturedOn)
        }
        return byWeek.map { SavingsWeek(it.key, it.value) }.sortedBy { it.weekStart }
    }

    // MARK: Presupuestos

    data class BudgetPeriodMet(val budgetId: String, val period: BudgetPeriod, val start: Instant, val end: Instant)

    /** Periodos cerrados donde el gasto no paso del limite y el usuario estuvo anotando lo suficiente. */
    fun metBudgetPeriods(input: Input, loggedDays: Set<Instant>): List<BudgetPeriodMet> {
        val result = mutableListOf<BudgetPeriodMet>()
        for (budget in input.budgets) {
            val unit = if (budget.period == BudgetPeriod.MONTHLY) Span.MONTH else Span.WEEK_OF_YEAR
            val minDays = if (budget.period == BudgetPeriod.MONTHLY) Rules.minLoggedDaysForMonthlyBudget else Rules.minLoggedDaysForWeeklyBudget

            // Primer periodo completo despues de crear el presupuesto.
            var start = startOf(unit, budget.createdAt)
            if (start < budget.createdAt) start = add(unit, 1, start)

            var guardCount = 0
            while (guardCount < 200) {
                guardCount += 1
                val end = add(unit, 1, start)
                if (end > now) break

                val daysLogged = loggedDays.count { it >= start && it < end }
                val spent = input.transactions.filter {
                    (it.movementType == MovementType.GASTO || it.movementType == MovementType.PAGO_PROVEEDOR) &&
                        it.category == budget.category && it.occurredAt >= start && it.occurredAt < end
                }.map { it.amount.abs() }.sumDecimal()

                if (daysLogged >= minDays && spent <= budget.limitAmount) {
                    result.add(BudgetPeriodMet(budget.id, budget.period, start, end))
                }
                start = end
            }
        }
        return result
    }

    // MARK: Insignias

    private fun makeBadges(
        input: Input,
        loggedDays: Set<Instant>,
        bestStreak: Int,
        savingsWeekStarts: List<Instant>,
        reviews: List<ContributionReview>,
        budgetPeriodsMet: List<BudgetPeriodMet>,
    ): List<HabitBadge> {
        val maxDaysInAMonth = loggedDays.groupBy { startOf(Span.MONTH, it) }.values.maxOfOrNull { it.size } ?: 0
        val bestSavingsRun = longestConsecutiveWeeks(savingsWeekStarts)
        val monthlyBudgetsMet = budgetPeriodsMet.count { it.period == BudgetPeriod.MONTHLY }

        val maturedByGoal = HashMap<String, BigDecimal>()
        for (review in reviews) {
            if (review.status != ContributionStatus.Matured) continue
            maturedByGoal[review.contribution.goalId] = (maturedByGoal[review.contribution.goalId] ?: BigDecimal.ZERO) + review.contribution.amount
        }
        val completedGoal = input.goals.any { (maturedByGoal[it.id] ?: BigDecimal.ZERO) >= it.targetAmount }

        return listOf(
            HabitBadge("first_step", "👣", L("Primer paso"), L("Anota tu primer movimiento."), if (loggedDays.isEmpty()) 0 else 1, 1),
            HabitBadge("streak_7", "🔥", L("Una semana seguida"), L("Anota algo 7 días seguidos."), bestStreak, 7),
            HabitBadge("streak_30", "⚡", L("Mes imparable"), L("Anota algo 30 días seguidos."), bestStreak, 30),
            HabitBadge("full_month", "📅", L("Mes completo"), L("Anota movimientos en 20 días de un mismo mes."), maxDaysInAMonth, 20),
            HabitBadge("first_goal", "🎯", L("Primera meta"), L("Crea una meta de ahorro."), if (input.goals.isEmpty()) 0 else 1, 1),
            HabitBadge("saver_4", "🐷", L("Ahorro constante"), L("4 semanas seguidas con un aporte que madura."), bestSavingsRun, 4),
            HabitBadge("saver_12", "🏦", L("Ahorrador de hierro"), L("12 semanas seguidas con un aporte que madura."), bestSavingsRun, 12),
            HabitBadge("goal_done", "🏆", L("Meta cumplida"), L("Completa una meta solo con aportes maduros."), if (completedGoal) 1 else 0, 1),
            HabitBadge("budget_1", "✅", L("Presupuesto cumplido"), L("Termina un periodo sin pasarte de un presupuesto."), budgetPeriodsMet.size, 1),
            HabitBadge("budget_3", "🧭", L("Disciplina"), L("Cumple 3 presupuestos mensuales."), monthlyBudgetsMet, 3),
            HabitBadge("receipt_1", "🧾", L("Factura verificada"), L("Escanea una factura que se verifique."), input.verifiedReceiptDates.size, 1),
            HabitBadge("receipt_10", "🔎", L("Cazador de facturas"), L("10 facturas verificadas."), input.verifiedReceiptDates.size, 10),
        )
    }

    private fun longestConsecutiveWeeks(weekStarts: List<Instant>): Int {
        var best = 0
        var run = 0
        var previous: Instant? = null
        for (week in weekStarts.toSet().sorted()) {
            run = if (previous != null && add(Span.WEEK_OF_YEAR, 1, previous) == week) run + 1 else 1
            best = maxOf(best, run)
            previous = week
        }
        return best
    }

    // MARK: Utilidades

    private fun startOf(unit: Span, date: Instant): Instant = when (unit) {
        Span.DAY -> calendar.startOfDay(date)
        Span.WEEK_OF_YEAR -> calendar.startOfWeek(date)
        Span.MONTH -> calendar.startOfMonth(date)
    }

    private fun add(unit: Span, value: Int, date: Instant): Instant = when (unit) {
        Span.DAY -> calendar.addDays(date, value)
        Span.WEEK_OF_YEAR -> calendar.addDays(date, 7 * value)
        Span.MONTH -> calendar.addMonths(date, value)
    }

    private fun addDays(days: Int, date: Instant): Instant = add(Span.DAY, days, date)
}

data class HabitBadge(
    val id: String,
    val emoji: String,
    val title: String,
    val detail: String,
    val current: Int,
    val target: Int,
) {
    val isEarned: Boolean get() = current >= target
    val progress: Double get() = if (target > 0) minOf(1.0, current.toDouble() / target) else 0.0
}

data class HabitLevel(
    val number: Int,
    /** Nombre en español (la llave); [name] es el que se muestra. */
    val nameKey: String,
    val emoji: String,
    val minXP: Int,
    /** null en el ultimo nivel. */
    val nextLevelXP: Int?,
) {
    /** Nombre del nivel en el idioma de la app. */
    val name: String get() = L(nameKey)

    /** 0...1 dentro del nivel actual. */
    fun progress(xp: Int): Double {
        val next = nextLevelXP ?: return 1.0
        if (next <= minXP) return 1.0
        return minOf(1.0, maxOf(0.0, (xp - minXP).toDouble() / (next - minXP)))
    }

    companion object {
        private val table = listOf(
            Triple("Semilla", "🌱", 0),
            Triple("Brote", "🌿", 100),
            Triple("Constante", "📅", 250),
            Triple("Ahorrador", "🐷", 500),
            Triple("Organizado", "🗂️", 900),
            Triple("Estratega", "♟️", 1500),
            Triple("Experto", "💼", 2400),
            Triple("Maestro", "🏅", 3600),
            Triple("Leyenda", "🏆", 5200),
            Triple("Leyenda dorada", "👑", 7500),
        )

        fun level(xp: Int): HabitLevel {
            val index = table.indexOfLast { xp >= it.third }.let { if (it < 0) 0 else it }
            val entry = table[index]
            return HabitLevel(index + 1, entry.first, entry.second, entry.third, table.getOrNull(index + 1)?.third)
        }
    }
}
