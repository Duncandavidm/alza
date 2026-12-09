package app.monavi.features.onboarding

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

// Lógica de Core/ y Shared/ de iOS que necesita el onboarding. Otro agente
// está portando core/: cuando exista, cada pieza se reemplaza por la suya.

internal val MC: MathContext = MathContext.DECIMAL128

/** `Decimal.roundedTo(_:)` (NSDecimalRound `.plain` = mitad hacia afuera). */
internal fun BigDecimal.roundedTo(scale: Int): BigDecimal = setScale(scale, RoundingMode.HALF_UP)

/** División con 34 dígitos (como `Decimal` de Swift); nunca usar `/` con BigDecimal. */
internal fun BigDecimal.dv(other: BigDecimal): BigDecimal = divide(other, MC)

internal fun BigDecimal.dv(other: Int): BigDecimal = divide(BigDecimal(other), MC)

internal fun BigDecimal.mul(other: Int): BigDecimal = multiply(BigDecimal(other))

internal fun ratio(part: BigDecimal, whole: BigDecimal): Double? =
    if (whole.signum() <= 0) null else part.dv(whole).toDouble()

/**
 * País y moneda (Shared/AppRegion.swift `AppCountry`).
 * TODO(core): reemplazar por core.AppCountry / core.AppRegion.
 */
enum class AppCountryLocal(val code: String, val flag: String, val countryName: String, val currencyCode: String, val currencyName: String) {
    PANAMA("PA", "🇵🇦", "Panamá", "USD", "Dólar estadounidense (USD)"),
    COLOMBIA("CO", "🇨🇴", "Colombia", "COP", "Peso colombiano (COP)");

    val fractionDigits: Int get() = if (this == COLOMBIA) 0 else 2

    /** "$3,480.00" (es_US) para Panamá; es_CO para Colombia. */
    val formatLocale: Locale get() = if (this == COLOMBIA) Locale.forLanguageTag("es-CO") else Locale.forLanguageTag("es-US")

    companion object {
        /** `AppCountry.current`: lo cambia la raíz al leer el perfil (applyCountry). */
        @Volatile var current: AppCountryLocal = PANAMA

        /** `AppCountry.colombiaEnabled` (bandera remota get_app_flags). */
        @Volatile var colombiaEnabled: Boolean = false

        val available: List<AppCountryLocal> get() = if (colombiaEnabled || current == COLOMBIA) entries else listOf(PANAMA)

        val suggested: AppCountryLocal
            get() = if (colombiaEnabled && Locale.getDefault().country == "CO") COLOMBIA else PANAMA

        fun fromCode(code: String?): AppCountryLocal? = entries.firstOrNull { it.code == code }

        /** `AppCountry.parseAmount`. */
        fun parseAmount(text: String): BigDecimal? {
            if (current == COLOMBIA) {
                val digits = text.replace("$", "").replace(".", "").replace(",", "").trim().replace(" ", "")
                return digits.toBigDecimalOrNull()
            }
            return text.replace(",", ".").trim().toBigDecimalOrNull()
        }

        /** `.formatted(.appCurrency)`: siempre con los decimales del país. */
        fun currency(value: BigDecimal): String {
            val c = current
            val format = NumberFormat.getCurrencyInstance(c.formatLocale)
            format.currency = Currency.getInstance(c.currencyCode)
            format.minimumFractionDigits = c.fractionDigits
            format.maximumFractionDigits = c.fractionDigits
            return format.format(value)
        }
    }
}

/**
 * Core/RecurringAmountParser.swift.
 * TODO(core): reemplazar por core.RecurringAmountParser.
 */
internal object RecurringAmountParserLocal {
    fun parse(text: String, isMoney: Boolean = true): BigDecimal? {
        var cleaned = text.trim().replace("$", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        if (isMoney && AppCountryLocal.current == AppCountryLocal.COLOMBIA) {
            val value = AppCountryLocal.parseAmount(cleaned) ?: return null
            return if (value.signum() > 0 && value < BigDecimal("100000000000")) value else null
        }
        val hasComma = ',' in cleaned
        val hasDot = '.' in cleaned
        if (hasComma && hasDot) {
            cleaned = if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(",", ".")
            } else {
                cleaned.replace(",", "")
            }
        } else if (hasComma) {
            val parts = cleaned.split(",")
            cleaned = if (parts.size == 2 && parts[1].length == 3) cleaned.replace(",", "") else cleaned.replace(",", ".")
        }
        if (!cleaned.all { it.isDigit() || it == '.' } || cleaned.count { it == '.' } > 1) return null
        val value = cleaned.toBigDecimalOrNull() ?: return null
        return if (value.signum() > 0 && value < BigDecimal(1_000_000)) value else null
    }
}

/** La tasa se escribe como la da el banco: al año (lo normal) o al mes. */
enum class InterestPeriod(val label: String) {
    ANNUAL("Al año"),
    MONTHLY("Al mes"),
}

/**
 * Core/CreditCardMath.swift (lo que usa el onboarding).
 * TODO(core): reemplazar por core.CreditCardMath.
 */
internal object CreditCardMathLocal {
    fun parse(text: String, isMoney: Boolean = true): BigDecimal? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val cleaned = trimmed.replace("%", "").replace("$", "")
        // "0" es válido aquí (tarjeta sin usar, tasa 0%).
        val plain = cleaned.replace(",", ".").toBigDecimalOrNull()
        if (plain != null && plain.signum() == 0) return BigDecimal.ZERO
        return RecurringAmountParserLocal.parse(cleaned, isMoney)
    }

    fun monthlyRate(text: String, period: InterestPeriod): BigDecimal? {
        val rate = parse(text, isMoney = false) ?: return null
        if (rate.signum() < 0) return null
        return when (period) {
            InterestPeriod.MONTHLY -> rate
            InterestPeriod.ANNUAL -> rate.dv(12).roundedTo(4)
        }
    }
}

/** `RecurringTransaction.weekdayName`: 1 = domingo … 7 = sábado. */
internal fun weekdayName(weekday: Int): String =
    listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado").getOrElse(weekday - 1) { "" }

/**
 * Core/DebtPayoffPlanner.swift (simulación avalancha y fechas).
 * TODO(core): reemplazar por core.DebtPayoffPlanner.
 */
internal object DebtPayoffPlannerLocal {
    data class Item(val name: String, val balance: BigDecimal, val monthlyRate: BigDecimal, val payment: BigDecimal)
    data class Result(val months: Int?, val totalInterest: BigDecimal)

    private const val MAX_MONTHS = 600

    fun simulateAvalanche(items: List<Item>, extra: BigDecimal = BigDecimal.ZERO): Result {
        val ordered = items.sortedWith { a, b ->
            if (a.monthlyRate.compareTo(b.monthlyRate) != 0) b.monthlyRate.compareTo(a.monthlyRate) else a.balance.compareTo(b.balance)
        }
        if (ordered.isEmpty()) return Result(0, BigDecimal.ZERO)
        val balances = ordered.map { it.balance.toDouble() }.toDoubleArray()
        val rates = ordered.map { it.monthlyRate.toDouble() / 100 }
        val payments = ordered.map { it.payment.toDouble() }
        val budget = payments.sum() + kotlin.math.max(extra.toDouble(), 0.0)
        val done = IntArray(ordered.size)
        var interest = 0.0
        var month = 0
        val epsilon = 0.005
        while (month < MAX_MONTHS && balances.any { it > epsilon }) {
            month += 1
            for (i in balances.indices) if (balances[i] > epsilon) {
                val charge = balances[i] * rates[i]
                balances[i] += charge
                interest += charge
            }
            var available = budget
            for (i in balances.indices) if (balances[i] > epsilon) {
                val pay = minOf(payments[i], balances[i], available)
                balances[i] -= pay
                available -= pay
            }
            for (i in balances.indices) if (balances[i] > epsilon && available > epsilon) {
                val pay = kotlin.math.min(available, balances[i])
                balances[i] -= pay
                available -= pay
            }
            for (i in balances.indices) if (balances[i] <= epsilon && done[i] == 0) done[i] = month
        }
        val allDone = done.all { it > 0 }
        return Result(if (allDone) done.max() else null, BigDecimal(interest).roundedTo(0))
    }

    fun date(afterMonths: Int, from: LocalDate = LocalDate.now()): LocalDate = from.plusMonths(afterMonths.toLong())

    /** "agosto de 2028". */
    fun monthText(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("LLLL 'de' yyyy", Locale.forLanguageTag("es")))
}

/** Core/SavingsAutomation.swift + EmergencyFundLadder.roundUp. TODO(core): reemplazar por core.SavingsAutomationMath. */
internal object SavingsAutomationMathLocal {
    val roundUpUnit: BigDecimal get() = if (AppCountryLocal.current == AppCountryLocal.COLOMBIA) BigDecimal(1_000) else BigDecimal.ONE
    val roundUpFlushAmount: BigDecimal get() = if (AppCountryLocal.current == AppCountryLocal.COLOMBIA) BigDecimal(20_000) else BigDecimal(5)

    fun roundUp(value: BigDecimal, unit: BigDecimal): BigDecimal {
        if (unit.signum() <= 0) return value
        return value.dv(unit).setScale(0, RoundingMode.UP).multiply(unit)
    }
}

/**
 * Core/GoalPlanner.swift: cuánto apartar al mes para cada meta según lo que
 * queda libre, con las deudas primero si hacen falta.
 * TODO(core): reemplazar por core.GoalPlanner.
 */
internal object GoalPlannerLocal {
    data class Request(val target: BigDecimal, val preferredMonths: Int)

    data class Plan(
        val monthly: BigDecimal,
        val startMonth: Int,
        val laterMonthly: BigDecimal?,
        val debtFreeMonths: Int?,
        val months: Int?,
        val preferredMonths: Int,
        val freeMoney: BigDecimal,
        val debtsFirst: Boolean,
    ) {
        val onTime: Boolean get() = months?.let { it <= preferredMonths } ?: false
        val limitMonths: Int get() = kotlin.math.max(120, preferredMonths * 3)
        val tooFar: Boolean get() = months?.let { it > limitMonths } ?: true
    }

    data class Capacity(val free: BigDecimal, val debtsFirst: Boolean, val before: BigDecimal, val after: BigDecimal, val debtFreeMonths: Int?)

    private const val MAX_MONTHS = 600
    private val minimumMonthly: BigDecimal get() = SavingsAutomationMathLocal.roundUpFlushAmount
    private val unit: BigDecimal get() = SavingsAutomationMathLocal.roundUpUnit

    fun debtsFirst(s: FinancialSnapshot): Boolean =
        s.overdueDebts.isNotEmpty() || s.expensiveDebts.isNotEmpty() || s.debtLevel >= FinancialSnapshot.DebtLevel.HIGH

    fun freeMoney(s: FinancialSnapshot): BigDecimal {
        val spending = s.realSpending
        if (s.usesRealData && spending != null && spending.signum() > 0) return s.income - maxOf(spending, s.commitments)
        return s.freeMoney
    }

    fun capacity(s: FinancialSnapshot, committed: BigDecimal = BigDecimal.ZERO): Capacity {
        val free = freeMoney(s)
        val first = debtsFirst(s)
        val half = floorToUnit(maxOf(free, BigDecimal.ZERO).dv(2))
        var before = half
        var after = half
        var debtFree: Int? = null
        if (first) {
            before = floorToUnit(maxOf(free, BigDecimal.ZERO).dv(10))
            val extra = maxOf(half - before, BigDecimal.ZERO)
            debtFree = DebtPayoffPlannerLocal.simulateAvalanche(debtItems(s), extra).months
            after = if (debtFree == null) before else floorToUnit(maxOf(free + s.debtPayments, BigDecimal.ZERO).dv(2))
        }
        return Capacity(free, first, meaningful(before - committed), meaningful(after - committed), debtFree)
    }

    fun plan(requests: List<Request>, s: FinancialSnapshot, committed: BigDecimal = BigDecimal.ZERO): List<Plan> {
        val limits = capacity(s, committed)
        val debtFree = limits.debtFreeMonths
        val needed = requests.map { ceilToUnit(maxOf(it.target, BigDecimal.ZERO).dv(kotlin.math.max(it.preferredMonths, 1))) }
        val remaining = requests.map { maxOf(it.target, BigDecimal.ZERO) }.toMutableList()
        val start = arrayOfNulls<Int>(requests.size)
        val startRate = Array(requests.size) { BigDecimal.ZERO }
        val laterRate = arrayOfNulls<BigDecimal>(requests.size)
        val done = Array<Int?>(requests.size) { if (remaining[it].signum() > 0) null else 0 }
        var month = 0
        while (month < MAX_MONTHS && remaining.any { it.signum() > 0 }) {
            month += 1
            val afterDebts = debtFree?.let { month > it } ?: false
            var room = if (afterDebts) limits.after else limits.before
            for (i in requests.indices) {
                if (remaining[i].signum() <= 0) continue
                val rate = minOf(needed[i], room)
                if (rate.signum() <= 0) continue
                if (start[i] == null) {
                    start[i] = month
                    startRate[i] = rate
                }
                if (debtFree != null && month == debtFree + 1 && laterRate[i] == null) laterRate[i] = rate
                val give = minOf(rate, remaining[i])
                remaining[i] = remaining[i] - give
                room -= give
                if (remaining[i].signum() <= 0) done[i] = month
            }
        }
        return requests.indices.map { i ->
            val begin = start[i] ?: 0
            val rate = laterRate[i]
            val later = if (debtFree != null && rate != null && rate > startRate[i] && begin <= debtFree) rate else null
            Plan(
                monthly = startRate[i],
                startMonth = begin,
                laterMonthly = later,
                debtFreeMonths = if (limits.debtsFirst) debtFree else null,
                months = done[i],
                preferredMonths = requests[i].preferredMonths,
                freeMoney = limits.free,
                debtsFirst = limits.debtsFirst,
            )
        }
    }

    fun text(plan: Plan, now: LocalDate = LocalDate.now()): String {
        fun money(value: BigDecimal) = AppCountryLocal.currency(value)
        fun whenText(months: Int) = DebtPayoffPlannerLocal.monthText(DebtPayoffPlannerLocal.date(months, now))
        val months = plan.months
        if (months == null || plan.tooFar) {
            if (plan.freeMoney.signum() <= 0) {
                return "Hoy tus pagos fijos y deudas se llevan todo lo que te entra: primero hay que liberar dinero, bajando gastos o subiendo ingresos."
            }
            return "Con lo que te queda libre hoy (unos ${money(plan.freeMoney)} al mes), esta meta tardaría más de ${plan.limitMonths / 12} años: primero baja gastos o deudas."
        }
        val debtFree = plan.debtFreeMonths
        if (plan.debtsFirst && debtFree != null) {
            val later = plan.laterMonthly
            if (later != null) {
                return "Primero tus deudas: mientras las pagas, aparta solo ${money(plan.monthly)} al mes. Cuando termines (${whenText(debtFree)}), sube a ${money(later)} y llegas en ${whenText(months)}."
            }
            if (plan.startMonth == debtFree + 1) {
                return "Primero tus deudas: cuando termines (${whenText(debtFree)}), aparta ${money(plan.monthly)} al mes y llegas en ${whenText(months)}."
            }
        }
        if (plan.startMonth > 1) {
            return "Cuando completes tu meta anterior, aparta ${money(plan.monthly)} al mes y llegas en ${whenText(months)}."
        }
        if (plan.onTime) return "Aparta ${money(plan.monthly)} al mes y llegas en ${whenText(months)}."
        return "Te quedan unos ${money(plan.freeMoney)} libres al mes: lo realista es apartar ${money(plan.monthly)} y llegar en ${whenText(months)}."
    }

    fun debtItems(s: FinancialSnapshot): List<DebtPayoffPlannerLocal.Item> =
        s.debts.filter { it.balance.signum() > 0 }.map {
            DebtPayoffPlannerLocal.Item(it.name, it.balance, maxOf(it.monthlyRate ?: BigDecimal.ZERO, BigDecimal.ZERO), FinancialSnapshot.minimum(it))
        }

    private fun meaningful(value: BigDecimal): BigDecimal = if (value >= minimumMonthly) value else BigDecimal.ZERO

    fun floorToUnit(value: BigDecimal): BigDecimal {
        if (value.signum() <= 0) return BigDecimal.ZERO
        return value.dv(unit).setScale(0, RoundingMode.DOWN).multiply(unit)
    }

    fun ceilToUnit(value: BigDecimal): BigDecimal {
        if (value.signum() <= 0) return BigDecimal.ZERO
        return SavingsAutomationMathLocal.roundUp(value, unit)
    }
}
