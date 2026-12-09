package app.monavi.core.plan

import app.monavi.core.AppCountry
import app.monavi.core.FinancialSnapshot
import app.monavi.core.L
import app.monavi.core.MonAviCalendar
import app.monavi.core.dividedBy
import app.monavi.core.maxOf
import app.monavi.core.roundedTo
import app.monavi.core.swiftDescription
import app.monavi.core.swiftRounded
import app.monavi.core.times
import java.math.BigDecimal
import java.time.Instant

// Port de MonAvi/Core/FinancialPlan.swift y de FinancialPlanLoader.trackedDays
// (MonAvi/Features/Insights/FinancialPlanView.swift).

/**
 * Método MonAvi: el plan de 7 pasos de cada persona, calculado con sus
 * datos reales. El paso actual es el primero que falta; un paso ya cumplido
 * aparece como hecho aunque los anteriores no lo estén.
 */
class FinancialPlan(val inputs: Inputs, val country: AppCountry = AppCountry.current) {
    data class Inputs(
        val snapshot: FinancialSnapshot,
        val accountsCount: Int,
        /** Movimientos de los últimos 90 días. */
        val recentTransactions: Int,
        /** Días distintos con al menos un movimiento en los últimos 30. */
        val trackedDays30: Int,
        val budgetsCount: Int,
    )

    enum class Status { DONE, CURRENT, UPCOMING }

    data class Step(
        val number: Int,
        val emoji: String,
        val title: String,
        /** Qué se logra en este paso (una línea). */
        val goal: String,
        val status: Status,
        /** 0...1, para la barra. */
        val progress: Double,
        /** Cómo va la persona, con sus números. */
        val detail: String,
        /** Lo que puede hacer esta semana. */
        val mission: String,
    ) {
        val id: Int get() = number
    }

    data class Readiness(
        val isReady: Boolean,
        val headline: String,
        /** Qué falta antes de invertir, en orden de prioridad. */
        val blockers: List<String>,
        /** Si está lista: cuánto podría destinar al mes (la mitad de su dinero libre). */
        val monthlyAmount: BigDecimal?,
    )

    companion object {
        /** Tasa mensual desde la que una deuda es cara: ≈18% al año en Panamá y ≈24% en Colombia. */
        fun expensiveMonthlyRate(country: AppCountry): BigDecimal =
            if (country == AppCountry.COLOMBIA) BigDecimal(2) else BigDecimal("1.5")

        const val TRACKED_DAYS_GOAL = 20
        const val BUDGETS_GOAL = 3
        const val TRANSACTIONS_GOAL = 30
        /** Meses de colchón que pide "¿Estás listo para invertir?". */
        val INVEST_READY_MONTHS: BigDecimal = BigDecimal(3)

        fun annualRateText(debt: FinancialSnapshot.DebtInput): String {
            val annual = ((debt.monthlyRate ?: BigDecimal.ZERO) * 12).toDouble()
            return "${annual.swiftRounded().toInt()}%"
        }
    }

    /** Ingreso extra de fin de año: el décimo tercer mes en Panamá, la prima en Colombia. */
    private val bonusName: String get() = if (country == AppCountry.COLOMBIA) L("la prima") else L("el décimo tercer mes")

    private val snapshot: FinancialSnapshot get() = inputs.snapshot

    /** Gasto mensual de referencia: lo real si hay datos; si no, los pagos fijos y mínimos. */
    val monthlyNeed: BigDecimal?
        get() {
            val need = maxOf(snapshot.realSpending ?: BigDecimal.ZERO, snapshot.commitments)
            return if (need.signum() > 0) need else null
        }

    /** Lo que tiene disponible para emergencias (cuentas + ahorros). */
    val saved: BigDecimal get() = maxOf(BigDecimal.ZERO, snapshot.cash.add(snapshot.savings))

    val netWorth: BigDecimal get() = snapshot.cash.add(snapshot.savings).subtract(snapshot.totalDebt)

    /** Meses de colchón para el paso 6. */
    val fullCushionMonths: BigDecimal get() = BigDecimal(if (snapshot.hasVariableIncome) 6 else 3)

    val overdueDebts: List<FinancialSnapshot.DebtInput>
        get() = snapshot.debts.filter { it.isOverdue && it.balance.signum() > 0 }

    /** Deudas caras, de la tasa más alta a la más baja (método avalancha). */
    val expensiveDebts: List<FinancialSnapshot.DebtInput>
        get() = snapshot.debts
            .filter { it.balance.signum() > 0 && (it.monthlyRate ?: BigDecimal.ZERO) >= expensiveMonthlyRate(country) }
            .sortedWith { a, b -> (b.monthlyRate ?: BigDecimal.ZERO).compareTo(a.monthlyRate ?: BigDecimal.ZERO) }

    // MARK: - Pasos

    val steps: List<Step>
        get() {
            val list = listOf(step1, step2, step3, step4, step5, step6, step7)
            val currentIndex = list.indexOfFirst { it.status != Status.DONE }
            return list.mapIndexed { index, step ->
                if (step.status == Status.DONE) step
                else step.copy(status = if (index == currentIndex) Status.CURRENT else Status.UPCOMING)
            }
        }

    val currentStep: Step? get() = steps.firstOrNull { it.status == Status.CURRENT }
    val completedCount: Int get() = steps.count { it.status == Status.DONE }

    private fun ratio(part: BigDecimal, whole: BigDecimal): Double {
        if (whole.signum() <= 0) return 0.0
        return minOf(1.0, maxOf(0.0, part.dividedBy(whole).toDouble()))
    }

    private fun money(value: BigDecimal): String = FinancialSnapshot.money(value)

    private val step1: Step
        get() {
            val enough = snapshot.realMonths >= 1 || inputs.recentTransactions >= TRANSACTIONS_GOAL
            val done = inputs.accountsCount > 0 && enough
            val detail = if (inputs.accountsCount == 0) {
                L("Agrega tus cuentas para ver tu foto completa.")
            } else {
                L("Tu patrimonio hoy: %@ (tienes %@ y debes %@).", money(netWorth), money(snapshot.cash.add(snapshot.savings)), money(snapshot.totalDebt))
            }
            return Step(
                number = 1, emoji = "📸", title = L("Conoce tu foto"),
                goal = L("Saber cuánto tienes, cuánto debes y en qué se te va el dinero."),
                status = if (done) Status.DONE else Status.UPCOMING,
                progress = if (done) 1.0 else minOf(inputs.recentTransactions, TRANSACTIONS_GOAL).toDouble() / TRANSACTIONS_GOAL,
                detail = detail,
                mission = if (done) {
                    L("Revisa tu patrimonio una vez al mes y procura que suba.")
                } else {
                    L("Anota todos tus gastos durante un mes, sin juzgarte. Llevas %@ movimientos.", "${inputs.recentTransactions}")
                },
            )
        }

    private val step2: Step
        get() {
            val done = inputs.budgetsCount >= BUDGETS_GOAL
            return Step(
                number = 2, emoji = "🧭", title = L("Dale un trabajo a cada dólar"),
                goal = L("Decidir antes en qué vas a usar tu dinero."),
                status = if (done) Status.DONE else Status.UPCOMING,
                progress = if (done) 1.0 else inputs.budgetsCount.toDouble() / BUDGETS_GOAL,
                detail = when (inputs.budgetsCount) {
                    0 -> L("Todavía no tienes presupuestos.")
                    1 -> L("Tienes 1 presupuesto.")
                    else -> L("Tienes %@ presupuestos.", "${inputs.budgetsCount}")
                },
                mission = if (done) {
                    L("El día que cobres, aparta primero tu ahorro y vive con el resto.")
                } else {
                    L("Crea presupuestos para tus categorías principales (comida, transporte, gustos). Te faltan %@.", "${BUDGETS_GOAL - inputs.budgetsCount}")
                },
            )
        }

    private val step3: Step
        get() {
            val days = inputs.trackedDays30
            val done = days >= TRACKED_DAYS_GOAL
            return Step(
                number = 3, emoji = "📅", title = L("Control constante"),
                goal = L("Anotar tus movimientos casi todos los días."),
                status = if (done) Status.DONE else Status.UPCOMING,
                progress = minOf(days, TRACKED_DAYS_GOAL).toDouble() / TRACKED_DAYS_GOAL,
                detail = L("Anotaste algo en %@ de los últimos 30 días.", "$days"),
                mission = if (done) {
                    L("Cada quincena compara lo gastado con tus presupuestos.")
                } else {
                    L("Cierra el día antes de dormir: un minuto para anotar lo que gastaste. Meta: %@ de 30 días.", "$TRACKED_DAYS_GOAL")
                },
            )
        }

    /**
     * Cuánto apartar por quincena para llegar a `target` en ~3 meses,
     * de $5 en $5 (mínimo $10) en Panamá y de $5.000 en $5.000 (mínimo $20.000) en Colombia.
     */
    private fun perQuincena(target: BigDecimal): BigDecimal {
        val missing = maxOf(BigDecimal.ZERO, target.subtract(saved))
        val raw = missing.dividedBy(6).toDouble()
        val (step, minimum) = if (country == AppCountry.COLOMBIA) 5000.0 to 20000.0 else 5.0 to 10.0
        val rounded = maxOf(minimum, Math.ceil(raw / step) * step)
        return BigDecimal(rounded)
    }

    private val step4: Step
        get() {
            val need = monthlyNeed ?: return Step(
                number = 4, emoji = "🛟", title = L("Colchón inicial"),
                goal = L("Tener al menos un mes de gastos guardado."),
                status = Status.UPCOMING, progress = 0.0,
                detail = L("Anota un mes de gastos para calcular tu meta."),
                mission = L("Mientras tanto, abre una cuenta de ahorro aparte para tu fondo de emergencia."),
            )
            val done = saved >= need
            return Step(
                number = 4, emoji = "🛟", title = L("Colchón inicial"),
                goal = L("Tener al menos un mes de gastos guardado."),
                status = if (done) Status.DONE else Status.UPCOMING,
                progress = ratio(saved, need),
                detail = L("Tienes %@ de %@ (un mes de tus gastos).", money(saved), money(need)),
                mission = if (done) {
                    L("Guarda este fondo en una cuenta aparte y úsalo solo para imprevistos.")
                } else {
                    L("Aparta %@ cada quincena. Te faltan %@.", money(perQuincena(need)), money(need.subtract(saved)))
                },
            )
        }

    private val step5: Step
        get() {
            val overdue = overdueDebts
            val expensive = expensiveDebts
            val done = overdue.isEmpty() && expensive.isEmpty()
            val detail: String
            val mission: String
            val late = overdue.firstOrNull()
            val top = expensive.firstOrNull()
            when {
                late != null -> {
                    detail = L("%@ está en mora.", late.name)
                    mission = L("Ponte al día con %@ antes que nada: la mora sube los intereses y daña tu historial.", late.name)
                }
                top != null -> {
                    detail = if (expensive.size == 1) {
                        L("%@ te cobra %@ al año.", top.name, annualRateText(top))
                    } else {
                        L("Tienes %@ deudas caras; la más cara es %@ (%@ al año).", "${expensive.size}", top.name, annualRateText(top))
                    }
                    mission = L("Paga el mínimo de todas y manda todo lo extra a %@. Cuando la termines, sigue con la siguiente.", top.name)
                }
                snapshot.debts.any { it.balance.signum() > 0 } -> {
                    detail = L("Tus deudas no tienen tasas altas.")
                    mission = L("Sigue pagando a tiempo y no sumes deudas nuevas para gustos.")
                }
                else -> {
                    detail = L("No tienes deudas. ¡Excelente!")
                    mission = L("Usa la tarjeta solo para lo presupuestado y págala completa cada mes.")
                }
            }
            return Step(
                number = 5, emoji = "✂️", title = L("Adiós deudas caras"),
                goal = L("Salir de las deudas con intereses altos o en mora."),
                status = if (done) Status.DONE else Status.UPCOMING,
                progress = if (done) 1.0 else 0.0,
                detail = detail,
                mission = mission,
            )
        }

    private val step6: Step
        get() {
            val months = fullCushionMonths
            val need = monthlyNeed ?: return Step(
                number = 6, emoji = "🏰", title = L("Colchón completo"),
                goal = L("Tener %@ meses de gastos guardados.", months.swiftDescription()),
                status = Status.UPCOMING, progress = 0.0,
                detail = L("Anota un mes de gastos para calcular tu meta."),
                mission = L("Usa %@ y los bonos para tu fondo.", bonusName),
            )
            val target = need.multiply(months)
            val done = saved >= target
            return Step(
                number = 6, emoji = "🏰", title = L("Colchón completo"),
                goal = if (snapshot.hasVariableIncome) {
                    L("Tener 6 meses de gastos guardados (tus ingresos varían).")
                } else {
                    L("Tener al menos 3 meses de gastos guardados (lo ideal, hasta 6).")
                },
                status = if (done) Status.DONE else Status.UPCOMING,
                progress = ratio(saved, target),
                detail = L("Tienes %@ de %@.", money(saved), money(target)),
                mission = if (done) {
                    L("Tu colchón está completo: protégelo y no lo uses para gustos.")
                } else {
                    L("Aparta %@ cada quincena y usa al menos la mitad de %@ y de los bonos.", money(perQuincena(target)), bonusName)
                },
            )
        }

    private val step7: Step
        get() {
            val readiness = this.readiness
            return Step(
                number = 7, emoji = "🌱", title = L("Pon tu dinero a trabajar"),
                goal = L("Empezar a invertir con lo que no vas a necesitar pronto."),
                status = if (readiness.isReady) Status.DONE else Status.UPCOMING,
                progress = if (readiness.isReady) 1.0 else 0.0,
                detail = readiness.headline,
                mission = if (readiness.isReady) {
                    L("Aprende las opciones básicas (plazo fijo, bonos, fondos) y compara riesgo, plazo y comisiones antes de elegir.")
                } else {
                    readiness.blockers.firstOrNull() ?: L("Completa los pasos anteriores.")
                },
            )
        }

    // MARK: - ¿Estás listo para invertir?

    val readiness: Readiness
        get() {
            val blockers = mutableListOf<String>()
            for (debt in overdueDebts) {
                blockers.add(L("Ponte al día con %@: está en mora y eso sube los intereses y daña tu historial.", debt.name))
            }
            for (debt in expensiveDebts) {
                if (debt.isOverdue) continue
                blockers.add(L("Primero termina de pagar %@: te cobra %@ al año y ninguna inversión segura te paga eso.", debt.name, annualRateText(debt)))
            }
            val over = snapshot.overspending
            if (over != null && over.signum() > 0) {
                blockers.add(L("Hoy gastas %@ más de lo que te entra al mes. Primero equilibra eso.", money(over)))
            }
            val need = monthlyNeed
            if (need != null) {
                val target = need.multiply(INVEST_READY_MONTHS)
                if (saved < target) {
                    blockers.add(L("Completa tu fondo de emergencia: te faltan %@ para tener 3 meses de gastos.", money(target.subtract(saved))))
                }
            } else {
                blockers.add(L("Anota al menos un mes de movimientos para saber si estás listo."))
            }

            if (blockers.isNotEmpty()) {
                return Readiness(false, L("Todavía no: primero asegura tu base."), blockers, null)
            }
            val free = maxOf(BigDecimal.ZERO, snapshot.freeMoney.subtract(snapshot.overspending ?: BigDecimal.ZERO))
            val amount = free.dividedBy(2).roundedTo(0)
            return Readiness(
                isReady = true,
                headline = L("¡Sí! Tienes tu colchón, no tienes deudas caras y gastas menos de lo que ganas."),
                blockers = emptyList(),
                monthlyAmount = if (amount.signum() > 0) amount else null,
            )
        }
}

object FinancialPlanLoader {
    /** Días distintos con movimientos en los últimos 30 días. */
    fun trackedDays(dates: List<Instant>, now: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current): Int {
        val start = calendar.addDays(now, -30)
        return dates.filter { it >= start && it <= now }.map { calendar.startOfDay(it) }.toSet().size
    }
}
