package app.monavi.core

import app.monavi.data.model.Account
import app.monavi.data.model.Bill
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.TransactionCategory
import java.math.BigDecimal
import java.time.Instant

// Port de MonAvi/Core/MoneyGuard.swift

/**
 * «El guardián de tu dinero»: revisa las cuentas y los movimientos y avisa
 * de los peligros con palabras simples. Lógica pura, sin red.
 */
data class MoneyGuard(
    val accounts: List<Account>,
    /** Movimientos de los ultimos ~4 meses. */
    val transactions: List<FinanceTransaction>,
    val budgets: List<BudgetProgress> = emptyList(),
    val pendingBills: List<Bill> = emptyList(),
    val now: Instant = Instant.now(),
    val calendar: MonAviCalendar = MonAviCalendar.current,
    val country: AppCountry = AppCountry.current,
) {
    data class Warning(
        val id: String,
        val severity: Severity,
        val emoji: String,
        val title: String,
        val message: String,
        val action: Action? = null,
        val actionTitle: String? = null,
    ) {
        enum class Severity { INFO, CAUTION, DANGER }

        sealed class Action {
            /** Abre «Anotar movimiento» como ingreso en esa cuenta. */
            data class RecordIncome(val accountId: String?) : Action()
            data class OpenBudget(val budgetId: String) : Action()
            data object OpenSpending : Action()
            data object OpenBills : Action()
        }
    }

    /** `DateInterval` de Foundation: `contains` incluye ambos extremos. */
    private data class Interval(val start: Instant, val end: Instant) {
        fun contains(date: Instant): Boolean = date >= start && date <= end
    }

    /** Montos por debajo de esto no merecen una alerta (centavos, redondeos). */
    val minimumAmount: BigDecimal get() = BigDecimal(if (country == AppCountry.COLOMBIA) 20_000 else 5)

    // MARK: - Resultado

    /** Todas las alertas, de la más grave a la más leve (estable dentro de la misma gravedad). */
    val warnings: List<Warning>
        get() = (negativeAccountWarnings + monthBalanceWarnings + billsWarnings + budgetWarnings + categorySpikeWarnings)
            .sortedByDescending { it.severity.ordinal }

    // MARK: - Cuentas en negativo

    /** Banco, efectivo, ahorros... en negativo. Las tarjetas y préstamos no cuentan. */
    val negativeAccounts: List<Account> get() = accounts.filter { !it.type.isLiability && it.balance.signum() < 0 }

    val negativeAccountWarnings: List<Warning>
        get() = negativeAccounts.map { account ->
            val money = money(account.balance.abs(), account.currency)
            Warning(
                id = "negative-${account.id}",
                severity = Warning.Severity.DANGER,
                emoji = "🚨",
                title = L("«%@» está en negativo", account.name),
                message = L("Quedó en -%@. No se puede gastar dinero que no hay: ¿te falta anotar un ingreso, o ese gasto salió de otra cuenta o de una tarjeta? Corrígelo para que tus números digan la verdad.", money),
                action = Warning.Action.RecordIncome(account.id),
                actionTitle = L("Anotar el ingreso"),
            )
        }

    // MARK: - Lo que entra y lo que sale este mes

    private val monthStart: Instant get() = calendar.startOfMonth(now)

    private fun monthInterval(offset: Int): Interval {
        val start = calendar.startOfMonth(calendar.addMonths(monthStart, offset))
        return Interval(start, calendar.addMonths(start, 1))
    }

    private fun isSpending(transaction: FinanceTransaction): Boolean =
        transaction.movementType == MovementType.GASTO || transaction.movementType == MovementType.PAGO_PROVEEDOR

    private fun income(interval: Interval): BigDecimal = transactions
        .filter { it.movementType == MovementType.INGRESO && interval.contains(it.occurredAt) }
        .sumOfDecimal { it.amount.abs() }

    private fun spending(interval: Interval): BigDecimal = transactions
        .filter { isSpending(it) && interval.contains(it.occurredAt) }
        .sumOfDecimal { it.amount.abs() }

    val monthIncome: BigDecimal get() = income(monthInterval(0))
    val monthSpending: BigDecimal get() = spending(monthInterval(0))
    val lastMonthIncome: BigDecimal get() = income(monthInterval(-1))
    val lastMonthSpending: BigDecimal get() = spending(monthInterval(-1))

    /** Todo el dinero propio: banco, efectivo, ahorros e inversión (sin tarjetas ni préstamos). */
    val ownMoney: BigDecimal get() = accounts.filter { !it.type.isLiability }.sumOfDecimal { it.balance }

    /** Alerta cuando se vive de lo guardado y queda menos de 3 meses de gastos. */
    private fun reservesWarning(spent: BigDecimal, withoutIncome: Boolean): Warning? {
        val monthly = maxOf(spent, lastMonthSpending)
        if (monthly < minimumAmount) return null
        val money = maxOf(ownMoney, BigDecimal.ZERO)
        val goal = monthly.multiply(EMERGENCY_MONTHS).roundedTo(0)
        if (money >= goal) return null
        val months = money.dividedBy(monthly).toDouble()
        val monthsText = when {
            months < 1 -> L("menos de un mes")
            months < 2 -> L("un mes")
            else -> L("unos %@ meses", "${months.toInt()}")
        }
        val opening = if (withoutIncome) {
            L("Este mes llevas %@ en gastos y no hay ingresos anotados: estás viviendo de lo que tienes guardado.", money(spent))
        } else {
            L("Este mes gastas más de lo que te entra y la diferencia sale de lo que tienes guardado.")
        }
        return Warning(
            id = "draining-reserves",
            severity = if (months < 1) Warning.Severity.DANGER else Warning.Severity.CAUTION,
            emoji = "🛟",
            title = L("Ojo: estás agotando tus reservas"),
            message = L(
                "%@ Con %@ te alcanza para %@ a este ritmo. Lo sano es tener siempre un fondo de emergencia de al menos 3 meses de gastos (%@): no lo dejes llegar a cero. Frena lo que no sea necesario y, cuando entre dinero, repón primero tu fondo.",
                opening, money(money), monthsText, money(goal),
            ),
            action = Warning.Action.OpenSpending,
            actionTitle = L("Ver en qué se va"),
        )
    }

    /** Con qué ingreso comparar: el de este mes o, si todavía no llega todo, el del mes pasado. */
    val referenceIncome: BigDecimal get() = maxOf(monthIncome, lastMonthIncome)

    /** Cuenta principal del día a día, para «Anotar el ingreso». */
    private val mainAccountId: String? get() = PrimaryAccount.defaultAccount(accounts, isInflow = true)?.id

    val monthBalanceWarnings: List<Warning>
        get() {
            val spent = monthSpending
            if (spent < minimumAmount) return emptyList()
            val reference = referenceIncome

            if (reference.signum() <= 0) {
                if (negativeAccounts.isNotEmpty()) return emptyList()
                if (ownMoney.signum() > 0) return listOfNotNull(reservesWarning(spent, withoutIncome = true))
                return listOf(
                    Warning(
                        id = "no-income",
                        severity = Warning.Severity.CAUTION,
                        emoji = "🤔",
                        title = L("¿De dónde sale el dinero?"),
                        message = L("Este mes llevas %@ en gastos, no hay ingresos anotados y tus cuentas están en cero. Si cobraste, anótalo; si estás pagando con la tarjeta, ten cuidado: así la deuda crece.", money(spent)),
                        action = Warning.Action.RecordIncome(mainAccountId),
                        actionTitle = L("Anotar un ingreso"),
                    ),
                )
            }

            if (spent > reference && spent.subtract(reference) >= minimumAmount) {
                reservesWarning(spent, withoutIncome = false)?.let { return listOf(it) }
                return listOf(
                    Warning(
                        id = "overspending-month",
                        severity = Warning.Severity.DANGER,
                        emoji = "🔥",
                        title = L("Este mes gastas más de lo que te entra"),
                        message = L("Llevas %@ en gastos y te entran %@: son %@ de más. Ese dinero sale de tus ahorros o de deuda. Frena los gastos que no sean necesarios hasta fin de mes.", money(spent), money(reference), money(spent.subtract(reference))),
                        action = Warning.Action.OpenSpending,
                        actionTitle = L("Ver en qué se va"),
                    ),
                )
            }

            // Todavía no se pasa, pero al ritmo que va, sí.
            val day = calendar.day(now)
            val daysInMonth = calendar.daysInMonth(now)
            if (day < 7 || day >= daysInMonth) return emptyList()
            val projected = spent.dividedBy(day).times(daysInMonth).roundedTo(0)
            if (projected <= reference.multiply(BigDecimal("1.05")) || projected.subtract(reference) < minimumAmount) return emptyList()
            val perDay = reference.subtract(spent).dividedBy(daysInMonth - day).roundedTo(if (country == AppCountry.COLOMBIA) 0 else 2)
            return listOf(
                Warning(
                    id = "pace-month",
                    severity = Warning.Severity.CAUTION,
                    emoji = "⏱️",
                    title = L("A este ritmo no te alcanza el mes"),
                    message = L("Vas en %@ y si sigues así terminarías el mes en unos %@, más de lo que te entra (%@). Para llegar bien, gasta como máximo %@ al día lo que queda del mes.", money(spent), money(projected), money(reference), money(maxOf(perDay, BigDecimal.ZERO))),
                    action = Warning.Action.OpenSpending,
                    actionTitle = L("Ver en qué se va"),
                ),
            )
        }

    // MARK: - Pagos de la semana

    /** Lo que hay para gastar hoy: banco y efectivo (sin ahorros ni deudas). */
    val availableCash: BigDecimal
        get() = maxOf(accounts.filter { !it.type.isReserve && !it.type.isLiability }.sumOfDecimal { it.balance }, BigDecimal.ZERO)

    val billsWarnings: List<Warning>
        get() {
            val today = calendar.startOfDay(now)
            val limit = calendar.addDays(today, 7)
            val soon = pendingBills.filter { calendar.startOfDay(it.dueDateValue) <= limit && !it.movementType.isInflow }
            if (soon.isEmpty()) return emptyList()
            val total = soon.sumOfDecimal { it.amount }
            val cash = availableCash
            if (total <= cash || total.subtract(cash) < minimumAmount) return emptyList()
            val overdue = soon.count { calendar.startOfDay(it.dueDateValue) < today }
            val count = if (soon.size == 1) L("un pago") else L("%@ pagos", "${soon.size}")
            val overdueText = when {
                overdue == 0 -> ""
                overdue == 1 -> L(" (uno vencido)")
                else -> L(" (%@ vencidos)", "$overdue")
            }
            return listOf(
                Warning(
                    id = "bills-week",
                    severity = if (overdue > 0) Warning.Severity.DANGER else Warning.Severity.CAUTION,
                    emoji = "📅",
                    title = L("No te alcanza para los pagos de la semana"),
                    message = L("Tienes %@ por %@%@ y solo %@ disponible. Paga primero lo esencial (casa, luz, agua, comida) y evita gastos extra hasta cubrirlos.", count, money(total), overdueText, money(cash)),
                    action = Warning.Action.OpenBills,
                    actionTitle = L("Ver pagos"),
                ),
            )
        }

    // MARK: - Presupuestos pasados

    val budgetWarnings: List<Warning>
        get() = budgets
            .filter { it.status == BudgetProgress.Status.OVER && it.spent.subtract(it.budget.limitAmount) >= minimumAmount }
            .sortedWith { a, b -> b.spent.subtract(b.budget.limitAmount).compareTo(a.spent.subtract(a.budget.limitAmount)) }
            .take(2)
            .map { progress ->
                Warning(
                    id = "budget-${progress.budget.id}",
                    severity = Warning.Severity.CAUTION,
                    emoji = CategoryDisplay.emoji(progress.budget.category) ?: "📊",
                    title = L("Te pasaste en %@", CategoryDisplay.label(progress.budget.category)),
                    message = L("Gastaste %@ de %@: %@ por encima de tu límite. Lo que gastes de más aquí sale de otra cosa.", money(progress.spent), money(progress.budget.limitAmount), money(progress.spent.subtract(progress.budget.limitAmount))),
                    action = Warning.Action.OpenBudget(progress.budget.id),
                    actionTitle = L("Ver presupuesto"),
                )
            }

    // MARK: - Categorías muy por encima de lo normal

    data class CategorySpike(val category: String, val current: BigDecimal, val average: BigDecimal) {
        val excess: BigDecimal get() = current.subtract(average)
        val percentAbove: Int
            get() {
                if (average.signum() <= 0) return 0
                return current.subtract(average).dividedBy(average).times(100).toDouble().swiftRounded().toInt()
            }
    }

    /** Categorías que este mes ya van 40% o más por encima de su promedio de los 3 meses anteriores. */
    val categorySpikes: List<CategorySpike>
        get() {
            val current = monthInterval(0)
            val previous = (1..3).map { monthInterval(-it) }
            val monthsWithData = previous.filter { interval -> transactions.any { interval.contains(it.occurredAt) } }
            if (monthsWithData.isEmpty()) return emptyList()

            val ignored = setOf(TransactionCategory.TRANSFERS.raw)
            val overBudget = budgets.filter { it.status == BudgetProgress.Status.OVER }.map { it.budget.category }.toSet()

            fun totals(interval: Interval): Map<String, BigDecimal> = transactions
                .filter { isSpending(it) && interval.contains(it.occurredAt) }
                .groupBy { it.category ?: "Otro" }
                .mapValues { (_, rows) -> rows.sumOfDecimal { it.amount.abs() } }

            val currentTotals = totals(current)
            val history = mutableMapOf<String, BigDecimal>()
            for (interval in monthsWithData) {
                for ((category, total) in totals(interval)) history[category] = (history[category] ?: BigDecimal.ZERO).add(total)
            }
            val months = BigDecimal(monthsWithData.size)

            return currentTotals.mapNotNull { (category, total) ->
                if (category in ignored || category in overBudget) return@mapNotNull null
                val past = history[category] ?: return@mapNotNull null
                if (past.signum() <= 0) return@mapNotNull null
                val average = past.dividedBy(months).roundedTo(2)
                if (total <= average.multiply(BigDecimal("1.4")) || total.subtract(average) < minimumAmount.times(4)) return@mapNotNull null
                CategorySpike(category, total, average)
            }.sortedByDescending { it.excess }
        }

    val categorySpikeWarnings: List<Warning>
        get() = categorySpikes.take(2).map { spike ->
            Warning(
                id = "spike-${spike.category}",
                severity = Warning.Severity.CAUTION,
                emoji = CategoryDisplay.emoji(spike.category) ?: "📈",
                title = L("Mucho gasto en %@", CategoryDisplay.label(spike.category)),
                message = L("Este mes llevas %@, un %@%% más que tu promedio (%@ al mes). ¿Vale la pena? Bájale un poco o ponle un presupuesto.", money(spike.current), "${spike.percentAbove}", money(spike.average)),
                action = Warning.Action.OpenSpending,
                actionTitle = L("Ver detalle"),
            )
        }

    // MARK: - Formato

    private fun money(value: BigDecimal, currency: String? = null): String = Companion.money(value, currency, country)

    companion object {
        /** Fondo de emergencia recomendado: 3 meses de gastos. */
        val EMERGENCY_MONTHS: BigDecimal = BigDecimal(3)

        /**
         * `value.formatted(.currency(code:))` / `.appCurrency`. Con un código
         * de moneda se usa el formato del país de esa moneda (USD como
         * Panamá, COP como Colombia); sin código, el del país de la app.
         */
        fun money(value: BigDecimal, currency: String? = null, country: AppCountry = AppCountry.current): String {
            val target = when (currency?.uppercase()) {
                null -> country
                "USD" -> AppCountry.PANAMA
                "COP" -> AppCountry.COLOMBIA
                else -> country
            }
            return MoneyFormat.appCurrency(value, target)
        }
    }
}
