package app.monavi.core.summary

import app.monavi.core.CategoryDisplay
import app.monavi.core.DateInterval
import app.monavi.core.L
import app.monavi.core.MonAviCalendar
import app.monavi.core.SpanishDates
import app.monavi.core.dividedBy
import app.monavi.core.sumDecimal
import app.monavi.core.swiftCapitalized
import app.monavi.core.times
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.TransactionCategory
import java.math.BigDecimal
import java.time.Instant

// Port de MonAvi/Features/Summary/SummaryCalculator.swift

/** Que se esta resumiendo: lo que sale o lo que entra. */
enum class SummaryKind(val raw: String) {
    EXPENSES("expenses"), INCOME("income");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            EXPENSES -> L("Gastos")
            INCOME -> L("Ingresos")
        }

    /** Transferencias e inversiones no son gasto ni ingreso real. */
    fun includes(type: MovementType): Boolean = when (this) {
        EXPENSES -> type == MovementType.GASTO || type == MovementType.PAGO_PROVEEDOR
        INCOME -> type == MovementType.INGRESO
    }

    /** Para pintar la variacion: subir en ingresos es bueno, en gastos no. */
    val increaseIsGood: Boolean get() = this == INCOME
}

enum class SummaryPeriod(val raw: String) {
    WEEK("week"), MONTH("month"), QUARTER("quarter"), LAST_6_MONTHS("last6Months"), YEAR_TO_DATE("yearToDate");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            WEEK -> L("Semanal")
            MONTH -> L("Mensual")
            QUARTER -> L("Trimestral")
            LAST_6_MONTHS -> L("Últimos 6 meses")
            YEAR_TO_DATE -> L("Año hasta la fecha")
        }

    enum class Unit { DAY, WEEK_OF_YEAR, MONTH, YEAR }

    /** De que tamaño es cada barra de la grafica. */
    val bucketComponent: Unit
        get() = when (this) {
            WEEK, MONTH -> Unit.DAY
            QUARTER -> Unit.WEEK_OF_YEAR
            LAST_6_MONTHS, YEAR_TO_DATE -> Unit.MONTH
        }
}

/** Una barra de la grafica. */
data class SummaryBucket(val interval: DateInterval, val label: String, val total: BigDecimal) {
    val id: Instant get() = interval.start
}

/** Una rebanada de la torta / una fila de la lista por categoria. */
data class SummaryCategoryTotal(
    /** El texto guardado en `transactions.category` (o "Sin categoría"). */
    val key: String,
    val total: BigDecimal,
    val count: Int,
    val previousTotal: BigDecimal,
) {
    val id: String get() = key
    val category: TransactionCategory? get() = TransactionCategory.fromRaw(key)
    /** Las propias del usuario muestran su emoji. */
    val emoji: String get() = CategoryDisplay.emoji(key) ?: "🏷️"
    val deltaPercent: BigDecimal? get() = SummarySnapshot.percentChange(previousTotal, total)
}

data class SummarySnapshot(
    val kind: SummaryKind,
    val period: SummaryPeriod,
    val interval: DateInterval,
    val previousInterval: DateInterval,
    /** Movimientos del periodo, filtrados por tipo y cuenta, del mas reciente al mas antiguo. */
    val transactions: List<FinanceTransaction>,
    val buckets: List<SummaryBucket>,
    val categories: List<SummaryCategoryTotal>,
    val total: BigDecimal,
    val previousTotal: BigDecimal,
    /** Promedio por barra, contando solo las barras que ya empezaron. */
    val averagePerBucket: BigDecimal,
    val title: String,
    val comparisonLabel: String,
) {
    val deltaPercent: BigDecimal? get() = percentChange(previousTotal, total)

    fun share(item: SummaryCategoryTotal): BigDecimal {
        if (total.signum() <= 0) return BigDecimal.ZERO
        return item.total.dividedBy(total) * 100
    }

    companion object {
        fun percentChange(previous: BigDecimal, current: BigDecimal): BigDecimal? {
            if (previous.signum() <= 0) return null
            return (current - previous).dividedBy(previous) * 100
        }
    }
}

/** Todos los calculos del Resumen, sin red ni UI. */
data class SummaryCalculator(
    val calendar: MonAviCalendar = MonAviCalendar.current,
    val now: Instant = Instant.now(),
) {
    // MARK: - Rangos de fechas

    /** El periodo a mostrar. `offset` 0 es el actual, -1 el anterior, etc. */
    fun interval(period: SummaryPeriod, offset: Int): DateInterval = when (period) {
        SummaryPeriod.WEEK -> shifted(SummaryPeriod.Unit.WEEK_OF_YEAR, 1, offset)
        SummaryPeriod.MONTH -> shifted(SummaryPeriod.Unit.MONTH, 1, offset)
        SummaryPeriod.QUARTER -> {
            val monthStart = startOf(SummaryPeriod.Unit.MONTH, now)
            val month = calendar.month(monthStart)
            val quarterStart = add(SummaryPeriod.Unit.MONTH, -((month - 1) % 3), monthStart)
            val start = add(SummaryPeriod.Unit.MONTH, 3 * offset, quarterStart)
            DateInterval(start, add(SummaryPeriod.Unit.MONTH, 3, start))
        }
        SummaryPeriod.LAST_6_MONTHS -> {
            val monthStart = startOf(SummaryPeriod.Unit.MONTH, now)
            val end = add(SummaryPeriod.Unit.MONTH, 1 + 6 * offset, monthStart)
            DateInterval(add(SummaryPeriod.Unit.MONTH, -6, end), end)
        }
        SummaryPeriod.YEAR_TO_DATE -> {
            // Mismo tramo del año (1 ene -> hoy) para que la comparacion sea justa.
            val yearStart = startOf(SummaryPeriod.Unit.YEAR, now)
            val elapsedMillis = maxOf(now.toEpochMilli() - yearStart.toEpochMilli(), 1000L)
            val start = add(SummaryPeriod.Unit.YEAR, offset, yearStart)
            val end = minOf(start.plusMillis(elapsedMillis), add(SummaryPeriod.Unit.YEAR, 1, start))
            DateInterval(start, end)
        }
    }

    /** Corta el periodo en barras alineadas a dias, semanas o meses. */
    fun bucketIntervals(period: SummaryPeriod, interval: DateInterval): List<DateInterval> {
        val result = mutableListOf<DateInterval>()
        var cursor = interval.start
        while (cursor < interval.end && result.size < 400) {
            val unit = period.bucketComponent
            val naturalEnd = add(unit, 1, startOf(unit, cursor))
            val next = minOf(naturalEnd, interval.end)
            if (next <= cursor) break
            result.add(DateInterval(cursor, next))
            cursor = next
        }
        return result
    }

    // MARK: - Snapshot

    fun snapshot(
        transactions: List<FinanceTransaction>,
        kind: SummaryKind,
        period: SummaryPeriod,
        offset: Int,
        accountId: String?,
    ): SummarySnapshot {
        val current = interval(period, offset)
        val previous = interval(period, offset - 1)

        val relevant = transactions.filter { kind.includes(it.movementType) && (accountId == null || it.accountId == accountId) }
        val inCurrent = relevant.filter { contains(current, it.occurredAt) }.sortedByDescending { it.occurredAt }
        val inPrevious = relevant.filter { contains(previous, it.occurredAt) }

        val buckets = bucketIntervals(period, current).map { bucket ->
            SummaryBucket(bucket, bucketLabel(bucket, period), sum(inCurrent.filter { contains(bucket, it.occurredAt) }))
        }

        val total = sum(inCurrent)
        val startedBuckets = buckets.count { it.interval.start <= now }
        val average = if (startedBuckets > 0) total.dividedBy(startedBuckets) else BigDecimal.ZERO

        return SummarySnapshot(
            kind = kind,
            period = period,
            interval = current,
            previousInterval = previous,
            transactions = inCurrent,
            buckets = buckets,
            categories = categoryTotals(inCurrent, inPrevious, kind),
            total = total,
            previousTotal = sum(inPrevious),
            averagePerBucket = average,
            title = title(period, current),
            comparisonLabel = comparisonLabel(period, previous),
        )
    }

    fun categoryKey(transaction: FinanceTransaction, kind: SummaryKind): String {
        val category = transaction.category?.trim(' ', '\t')
        if (!category.isNullOrEmpty()) return category
        return if (kind == SummaryKind.INCOME) TransactionCategory.INCOME.raw else uncategorizedKey
    }

    private fun categoryTotals(
        current: List<FinanceTransaction>,
        previous: List<FinanceTransaction>,
        kind: SummaryKind,
    ): List<SummaryCategoryTotal> {
        val currentGroups = current.groupBy { categoryKey(it, kind) }
        val previousGroups = previous.groupBy { categoryKey(it, kind) }
        return currentGroups.map { (key, items) ->
            SummaryCategoryTotal(key, sum(items), items.size, sum(previousGroups[key] ?: emptyList()))
        }
            .filter { it.total.signum() > 0 }
            .sortedWith { lhs, rhs -> if (lhs.total.compareTo(rhs.total) != 0) rhs.total.compareTo(lhs.total) else lhs.key.compareTo(rhs.key) }
    }

    // MARK: - Textos

    fun bucketLabel(bucket: DateInterval, period: SummaryPeriod): String {
        val format = when (period) {
            SummaryPeriod.WEEK -> "EEE"
            SummaryPeriod.MONTH -> "d"
            SummaryPeriod.QUARTER -> "d MMM"
            SummaryPeriod.LAST_6_MONTHS, SummaryPeriod.YEAR_TO_DATE -> "MMM"
        }
        return formatted(bucket.start, format).replace(".", "").swiftCapitalized()
    }

    fun title(period: SummaryPeriod, interval: DateInterval): String {
        val lastInstant = interval.end.minusSeconds(1)
        return when (period) {
            SummaryPeriod.WEEK -> "${formatted(interval.start, "d MMM")} – ${formatted(lastInstant, "d MMM")}"
            SummaryPeriod.MONTH -> formatted(interval.start, "MMMM yyyy").swiftCapitalized()
            SummaryPeriod.QUARTER -> {
                val quarter = (calendar.month(interval.start) - 1) / 3 + 1
                L("T%@ %@", "$quarter", "${calendar.year(interval.start)}")
            }
            SummaryPeriod.LAST_6_MONTHS ->
                "${formatted(interval.start, "MMM")} – ${formatted(lastInstant, "MMM yyyy")}".replace(".", "").swiftCapitalized()
            SummaryPeriod.YEAR_TO_DATE ->
                L("%@ hasta el %@", "${calendar.year(interval.start)}", formatted(lastInstant, "d MMM")).replace(".", "")
        }
    }

    /** Titulo largo de una barra seleccionada ("Lunes 14 de septiembre"). */
    fun selectionTitle(bucket: DateInterval, period: SummaryPeriod): String = when (period.bucketComponent) {
        SummaryPeriod.Unit.DAY -> capitalizedFirst(formatted(bucket.start, L("EEEE d 'de' MMMM")))
        SummaryPeriod.Unit.WEEK_OF_YEAR -> L("Semana del %@", formatted(bucket.start, "d MMM")).replace(".", "")
        else -> formatted(bucket.start, "MMMM yyyy").swiftCapitalized()
    }

    /** Encabezado de cada dia en la lista de movimientos. */
    fun dayTitle(day: Instant): String {
        if (calendar.isSameDay(day, now)) return L("Hoy")
        if (calendar.isSameDay(day, calendar.addDays(now, -1))) return L("Ayer")
        return capitalizedFirst(formatted(day, "EEEE, d MMM")).replace(".", "")
    }

    fun comparisonLabel(period: SummaryPeriod, previous: DateInterval): String = when (period) {
        SummaryPeriod.WEEK -> L("vs semana anterior")
        SummaryPeriod.MONTH -> L("frente a %@", formatted(previous.start, "MMMM"))
        SummaryPeriod.QUARTER -> L("vs trimestre anterior")
        SummaryPeriod.LAST_6_MONTHS -> L("vs 6 meses anteriores")
        SummaryPeriod.YEAR_TO_DATE -> L("vs mismo periodo de %@", "${calendar.year(previous.start)}")
    }

    // MARK: - Utilidades

    private fun sum(transactions: List<FinanceTransaction>): BigDecimal = transactions.map { it.amount.abs() }.sumDecimal()

    /** Intervalo semiabierto [start, end): la medianoche del dia 1 cae en el mes nuevo. */
    private fun contains(interval: DateInterval, date: Instant): Boolean = date >= interval.start && date < interval.end

    private fun shifted(unit: SummaryPeriod.Unit, length: Int, offset: Int): DateInterval {
        val start = add(unit, offset * length, startOf(unit, now))
        return DateInterval(start, add(unit, length, start))
    }

    private fun startOf(unit: SummaryPeriod.Unit, date: Instant): Instant = when (unit) {
        SummaryPeriod.Unit.DAY -> calendar.startOfDay(date)
        SummaryPeriod.Unit.WEEK_OF_YEAR -> calendar.startOfWeek(date)
        SummaryPeriod.Unit.MONTH -> calendar.startOfMonth(date)
        SummaryPeriod.Unit.YEAR -> calendar.startOfDay(calendar.localDate(date).withDayOfYear(1))
    }

    private fun add(unit: SummaryPeriod.Unit, value: Int, date: Instant): Instant = when (unit) {
        SummaryPeriod.Unit.DAY -> calendar.addDays(date, value)
        SummaryPeriod.Unit.WEEK_OF_YEAR -> calendar.addDays(date, 7 * value)
        SummaryPeriod.Unit.MONTH -> calendar.addMonths(date, value)
        SummaryPeriod.Unit.YEAR -> calendar.addYears(date, value)
    }

    private fun capitalizedFirst(text: String): String = text.take(1).uppercase() + text.drop(1)

    private fun formatted(date: Instant, format: String): String = SpanishDates.format(date, calendar.zone, format)

    companion object {
        val uncategorizedKey: String get() = L("Sin categoría")
    }
}

/** Reglas del teclado de montos: un solo punto, maximo 2 decimales, sin ceros a la izquierda, maximo 9 enteros. */
object AmountKeypad {
    sealed class Key {
        data class Digit(val value: Int) : Key()
        data object Dot : Key()
        data object Delete : Key()
    }

    fun applying(key: Key, text: String): String = when (key) {
        Key.Delete -> text.dropLast(1)
        Key.Dot -> if (text.contains(".")) text else if (text.isEmpty()) "0." else "$text."
        is Key.Digit -> {
            val digit = key.value.toString()
            val dotIndex = text.indexOf('.')
            if (dotIndex >= 0) {
                val decimals = text.substring(dotIndex + 1)
                if (decimals.length >= 2) text else text + digit
            } else if (text == "0") {
                digit
            } else if (text.length >= 9) {
                text
            } else {
                text + digit
            }
        }
    }
}
