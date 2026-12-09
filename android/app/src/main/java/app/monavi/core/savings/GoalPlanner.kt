package app.monavi.core.savings

import app.monavi.core.FinancialSnapshot
import app.monavi.core.L
import app.monavi.core.MonAviCalendar
import app.monavi.core.MoneyFormat
import app.monavi.core.debts.DebtPayoffPlanner
import app.monavi.core.dividedBy
import app.monavi.core.maxOf
import app.monavi.core.minOf
import app.monavi.data.model.DebtPayoffStrategy
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.util.UUID

// Port de MonAvi/Core/GoalPlanner.swift

/**
 * Metas que caben en el bolsillo (1.1.5): cuánto apartar al mes para cada
 * meta según lo que de verdad le queda libre, y cuándo llega. Lógica pura.
 */
object GoalPlanner {
    data class Request(
        val target: BigDecimal,
        /** Plazo que eligió, en meses (12 = 1 año). */
        val preferredMonths: Int,
    )

    data class Plan(
        /** Lo que aparta al mes cuando empieza (0 si no puede). */
        val monthly: BigDecimal,
        /** Mes en que empieza a apartar (1 = el mes que viene; 0 = nunca). */
        val startMonth: Int,
        /** Lo que aparta cuando termina de pagar sus deudas, si sube. */
        val laterMonthly: BigDecimal?,
        /** Meses hasta quedar sin deudas (solo cuando primero van las deudas). */
        val debtFreeMonths: Int?,
        /** Meses hasta llegar. null si con lo de hoy no llega nunca. */
        val months: Int?,
        val preferredMonths: Int,
        /** Lo que le queda libre al mes después de pagos fijos y deudas. */
        val freeMoney: BigDecimal,
        val debtsFirst: Boolean,
    ) {
        val onTime: Boolean get() = months?.let { it <= preferredMonths } ?: false

        /** Más allá de esto no es un plan: primero hay que liberar dinero. */
        val limitMonths: Int get() = maxOf(120, preferredMonths * 3)

        val tooFar: Boolean get() = months?.let { it > limitMonths } ?: true
    }

    /** Lo que se puede apartar al mes antes y después de las deudas. */
    data class Capacity(
        val free: BigDecimal,
        val debtsFirst: Boolean,
        val before: BigDecimal,
        val after: BigDecimal,
        val debtFreeMonths: Int?,
    )

    const val MAX_MONTHS = 600

    /** Menos que esto al mes no vale la pena proponerlo. */
    val minimumMonthly: BigDecimal get() = SavingsAutomationMath.roundUpFlushAmount

    private val unit: BigDecimal get() = SavingsAutomationMath.roundUpUnit

    /** Primero las deudas: en mora, caras o que ya pesan demasiado. */
    fun debtsFirst(snapshot: FinancialSnapshot): Boolean =
        snapshot.overdueDebts.isNotEmpty() || snapshot.expensiveDebts.isNotEmpty() || snapshot.debtLevel >= FinancialSnapshot.DebtLevel.HIGH

    /** Lo libre al mes: con movimientos reales, lo que de verdad sobra. */
    fun freeMoney(snapshot: FinancialSnapshot): BigDecimal {
        val spending = snapshot.realSpending
        if (snapshot.usesRealData && spending != null && spending.signum() > 0) {
            return snapshot.income.subtract(maxOf(spending, snapshot.commitments))
        }
        return snapshot.freeMoney
    }

    fun capacity(snapshot: FinancialSnapshot, committed: BigDecimal = BigDecimal.ZERO): Capacity {
        val free = freeMoney(snapshot)
        val first = debtsFirst(snapshot)
        val half = floorToUnit(maxOf(free, BigDecimal.ZERO).dividedBy(2))
        var before = half
        var after = half
        var debtFree: Int? = null
        if (first) {
            before = floorToUnit(maxOf(free, BigDecimal.ZERO).dividedBy(10))
            val extra = maxOf(half.subtract(before), BigDecimal.ZERO)
            debtFree = DebtPayoffPlanner.simulate(debtItems(snapshot), extra, DebtPayoffStrategy.AVALANCHE).months
            after = if (debtFree == null) before else floorToUnit(maxOf(free.add(snapshot.debtPayments), BigDecimal.ZERO).dividedBy(2))
        }
        return Capacity(
            free = free,
            debtsFirst = first,
            before = meaningful(before.subtract(committed)),
            after = meaningful(after.subtract(committed)),
            debtFreeMonths = debtFree,
        )
    }

    /** Un plan por meta, en el mismo orden. `committed`: lo que ya aparta al mes para otras metas. */
    fun plan(requests: List<Request>, snapshot: FinancialSnapshot, committed: BigDecimal = BigDecimal.ZERO): List<Plan> {
        val limits = capacity(snapshot, committed)
        val debtFree = limits.debtFreeMonths
        val needed = requests.map { ceilToUnit(maxOf(it.target, BigDecimal.ZERO).dividedBy(maxOf(it.preferredMonths, 1))) }
        val remaining = requests.map { maxOf(it.target, BigDecimal.ZERO) }.toMutableList()
        val start = MutableList<Int?>(requests.size) { null }
        val startRate = MutableList(requests.size) { BigDecimal.ZERO }
        val laterRate = MutableList<BigDecimal?>(requests.size) { null }
        val done = remaining.map { if (it.signum() > 0) null else 0 }.toMutableList()

        var month = 0
        while (month < MAX_MONTHS && remaining.any { it.signum() > 0 }) {
            month += 1
            val afterDebts = debtFree?.let { month > it } ?: false
            var room = if (afterDebts) limits.after else limits.before
            for (index in requests.indices) {
                if (remaining[index].signum() <= 0) continue
                val rate = minOf(needed[index], room)
                if (rate.signum() <= 0) continue
                if (start[index] == null) {
                    start[index] = month
                    startRate[index] = rate
                }
                if (debtFree != null && month == debtFree + 1 && laterRate[index] == null) laterRate[index] = rate
                val give = minOf(rate, remaining[index])
                remaining[index] = remaining[index].subtract(give)
                room = room.subtract(give)
                if (remaining[index].signum() <= 0) done[index] = month
            }
        }

        return requests.indices.map { index ->
            val begin = start[index] ?: 0
            var later: BigDecimal? = null
            val rate = laterRate[index]
            if (debtFree != null && rate != null && rate > startRate[index] && begin <= debtFree) later = rate
            Plan(
                monthly = startRate[index],
                startMonth = begin,
                laterMonthly = later,
                debtFreeMonths = if (limits.debtsFirst) debtFree else null,
                months = done[index],
                preferredMonths = requests[index].preferredMonths,
                freeMoney = limits.free,
                debtsFirst = limits.debtsFirst,
            )
        }
    }

    /**
     * Parte de cada ingreso que «Págate primero» propone apartar: el 10 %
     * como máximo; menos si le queda poco libre o primero van las deudas;
     * 0 si hoy no puede. Sin ingreso declarado, el 10 % de siempre.
     */
    fun payYourselfFirstShare(snapshot: FinancialSnapshot): BigDecimal {
        val tenPercent = BigDecimal.ONE.dividedBy(10)
        if (snapshot.income.signum() <= 0) return tenPercent
        val before = capacity(snapshot).before
        return minOf(before.dividedBy(snapshot.income), tenPercent)
    }

    /** La explicación de un plan, en una o dos frases. */
    fun text(plan: Plan, now: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current): String {
        fun money(value: BigDecimal): String = MoneyFormat.appCurrency(value)
        fun whenText(months: Int): String =
            DebtPayoffPlanner.monthText(DebtPayoffPlanner.date(months, now, calendar), calendar)

        val months = plan.months
        if (months == null || plan.tooFar) {
            if (plan.freeMoney.signum() <= 0) {
                return L("Hoy tus pagos fijos y deudas se llevan todo lo que te entra: primero hay que liberar dinero, bajando gastos o subiendo ingresos.")
            }
            return L(
                "Con lo que te queda libre hoy (unos %@ al mes), esta meta tardaría más de %@ años: primero baja gastos o deudas.",
                money(plan.freeMoney), "${plan.limitMonths / 12}",
            )
        }
        val debtFree = plan.debtFreeMonths
        if (plan.debtsFirst && debtFree != null) {
            val later = plan.laterMonthly
            if (later != null) {
                return L(
                    "Primero tus deudas: mientras las pagas, aparta solo %@ al mes. Cuando termines (%@), sube a %@ y llegas en %@.",
                    money(plan.monthly), whenText(debtFree), money(later), whenText(months),
                )
            }
            if (plan.startMonth == debtFree + 1) {
                return L(
                    "Primero tus deudas: cuando termines (%@), aparta %@ al mes y llegas en %@.",
                    whenText(debtFree), money(plan.monthly), whenText(months),
                )
            }
        }
        if (plan.startMonth > 1) {
            return L("Cuando completes tu meta anterior, aparta %@ al mes y llegas en %@.", money(plan.monthly), whenText(months))
        }
        if (plan.onTime) return L("Aparta %@ al mes y llegas en %@.", money(plan.monthly), whenText(months))
        return L(
            "Te quedan unos %@ libres al mes: lo realista es apartar %@ y llegar en %@.",
            money(plan.freeMoney), money(plan.monthly), whenText(months),
        )
    }

    // MARK: - Ayudas

    fun debtItems(snapshot: FinancialSnapshot): List<DebtPayoffPlanner.Item> =
        snapshot.debts.filter { it.balance.signum() > 0 }.map {
            DebtPayoffPlanner.Item(
                id = UUID.randomUUID().toString(),
                name = it.name,
                balance = it.balance,
                monthlyRate = maxOf(it.monthlyRate ?: BigDecimal.ZERO, BigDecimal.ZERO),
                payment = FinancialSnapshot.minimum(it),
            )
        }

    private fun meaningful(value: BigDecimal): BigDecimal = if (value >= minimumMonthly) value else BigDecimal.ZERO

    fun floorToUnit(value: BigDecimal): BigDecimal {
        if (value.signum() <= 0) return BigDecimal.ZERO
        return value.dividedBy(unit).setScale(0, RoundingMode.FLOOR).multiply(unit)
    }

    fun ceilToUnit(value: BigDecimal): BigDecimal {
        if (value.signum() <= 0) return BigDecimal.ZERO
        return EmergencyFundLadder.roundUp(value, unit)
    }
}
