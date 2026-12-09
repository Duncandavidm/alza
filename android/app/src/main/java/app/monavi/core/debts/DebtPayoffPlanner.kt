package app.monavi.core.debts

import app.monavi.core.AppCountry
import app.monavi.core.L
import app.monavi.core.MonAviCalendar
import app.monavi.core.SpanishDates
import app.monavi.core.roundedTo
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtPayoffStrategy
import app.monavi.data.model.DebtStatus
import java.math.BigDecimal
import java.time.Instant

// Port de MonAvi/Core/DebtPayoffPlanner.swift

/**
 * «Tu fecha de libertad» (1.1.5): mes a mes, cuándo termina de pagar cada
 * deuda y todas juntas, y cuánto cambia si paga algo extra. Lógica pura.
 */
object DebtPayoffPlanner {
    data class Item(
        val id: String,
        val name: String,
        val balance: BigDecimal,
        /** % al mes (ej. 2 = 2% al mes). 0 si no la anotó. */
        val monthlyRate: BigDecimal,
        /** Lo que paga cada mes en esta deuda. */
        val payment: BigDecimal,
    )

    data class Result(
        /** Meses hasta terminar cada deuda (1 = el mes que viene). */
        val monthsByDebt: Map<String, Int>,
        /** Meses hasta quedar sin deudas. null si alguna no termina nunca. */
        val months: Int?,
        val totalInterest: BigDecimal,
    ) {
        val debtFree: Boolean get() = months != null
    }

    /** Más de 50 años: se toma como «no termina nunca». */
    const val MAX_MONTHS = 600

    fun items(debts: List<Debt>): List<Item> = debts
        .filter { it.status != DebtStatus.PAID_OFF && it.balance.signum() > 0 }
        .map {
            Item(
                id = it.id,
                name = it.creditor,
                balance = it.balance,
                monthlyRate = (it.interestRateMonthly ?: BigDecimal.ZERO).max(BigDecimal.ZERO),
                payment = it.estimatedMinimum,
            )
        }

    /** Orden en que se le pone lo extra a cada deuda. */
    fun order(items: List<Item>, strategy: DebtPayoffStrategy): List<Item> = when (strategy) {
        DebtPayoffStrategy.AVALANCHE -> items.sortedWith { a, b ->
            if (a.monthlyRate.compareTo(b.monthlyRate) != 0) b.monthlyRate.compareTo(a.monthlyRate) else a.balance.compareTo(b.balance)
        }
        DebtPayoffStrategy.SNOWBALL -> items.sortedWith { a, b ->
            if (a.balance.compareTo(b.balance) != 0) a.balance.compareTo(b.balance) else b.monthlyRate.compareTo(a.monthlyRate)
        }
    }

    fun simulate(items: List<Item>, extra: BigDecimal = BigDecimal.ZERO, strategy: DebtPayoffStrategy): Result {
        val ordered = order(items, strategy)
        if (ordered.isEmpty()) return Result(emptyMap(), 0, BigDecimal.ZERO)

        val balances = ordered.map { it.balance.toDouble() }.toDoubleArray()
        val rates = ordered.map { it.monthlyRate.toDouble() / 100 }
        val payments = ordered.map { it.payment.toDouble() }
        val budget = payments.sum() + maxOf(extra.toDouble(), 0.0)
        val done = linkedMapOf<String, Int>()
        var interest = 0.0
        var month = 0
        val epsilon = 0.005

        while (month < MAX_MONTHS && balances.any { it > epsilon }) {
            month += 1
            for (index in balances.indices) {
                if (balances[index] <= epsilon) continue
                val charge = balances[index] * rates[index]
                balances[index] += charge
                interest += charge
            }
            var available = budget
            // Primero el pago de cada deuda...
            for (index in balances.indices) {
                if (balances[index] <= epsilon) continue
                val pay = minOf(payments[index], balances[index], available)
                balances[index] -= pay
                available -= pay
            }
            // ...y lo que sobra (lo extra y lo que se liberó) a la que toca.
            for (index in balances.indices) {
                if (!(balances[index] > epsilon && available > epsilon)) continue
                val pay = minOf(available, balances[index])
                balances[index] -= pay
                available -= pay
            }
            for (index in balances.indices) {
                if (balances[index] <= epsilon && done[ordered[index].id] == null) done[ordered[index].id] = month
            }
        }

        val allDone = done.size == ordered.size
        return Result(
            monthsByDebt = done,
            months = if (allDone) (done.values.maxOrNull() ?: 0) else null,
            totalInterest = BigDecimal(interest).roundedTo(0),
        )
    }

    /** Lo que cambia al pagar `extra` más al mes. */
    data class Comparison(val base: Result, val withExtra: Result) {
        /** Meses que se adelanta (null si alguna de las dos no termina). */
        val monthsSooner: Int?
            get() {
                val before = base.months ?: return null
                val after = withExtra.months ?: return null
                return before - after
            }

        val interestSaved: BigDecimal get() = base.totalInterest.subtract(withExtra.totalInterest).max(BigDecimal.ZERO)
    }

    fun compare(items: List<Item>, extra: BigDecimal, strategy: DebtPayoffStrategy): Comparison =
        Comparison(simulate(items, strategy = strategy), simulate(items, extra, strategy))

    /** El mes en que termina: hoy + `months` meses. */
    fun date(afterMonths: Int, from: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current): Instant =
        calendar.addMonths(from, afterMonths)

    /** «agosto de 2028». */
    fun monthText(date: Instant, calendar: MonAviCalendar = MonAviCalendar.current): String =
        SpanishDates.monthYear(date, calendar.zone)

    /** Montos para el simulador de «pagar más al mes». */
    val extraOptions: List<BigDecimal>
        get() = if (AppCountry.current == AppCountry.COLOMBIA) {
            listOf(50_000, 100_000, 200_000, 500_000).map { BigDecimal(it) }
        } else {
            listOf(25, 50, 100, 200).map { BigDecimal(it) }
        }

    /** «2 años y 3 meses». */
    fun durationText(months: Int): String {
        val years = months / 12
        val rest = months % 12
        val yearText = if (years == 1) L("1 año") else L("%@ años", "$years")
        val monthText = if (rest == 1) L("1 mes") else L("%@ meses", "$rest")
        if (years == 0) return monthText
        if (rest == 0) return yearText
        return L("%@ y %@", yearText, monthText)
    }
}
