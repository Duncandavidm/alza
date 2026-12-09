package app.monavi.core

import java.math.BigDecimal
import java.math.RoundingMode

// Port de MonAvi/Core/CreditCardMath.swift y MonAvi/Core/RecurringAmountParser.swift

/** Como da el banco la tasa: casi siempre al año, a veces al mes. MonAvi guarda la mensual. */
enum class InterestPeriod(val raw: String) {
    ANNUAL("annual"),
    MONTHLY("monthly");

    val id: String get() = raw

    val label: String get() = if (this == ANNUAL) L("Al año") else L("Al mes")
}

/** Cuentas de una tarjeta de credito. */
object CreditCardMath {
    /** `isMoney = false` para tasas de interes. */
    fun parse(text: String, isMoney: Boolean = true, country: AppCountry = AppCountry.current): BigDecimal? {
        val trimmed = text.trim { it == ' ' || it == '\t' }
        if (trimmed.isEmpty()) return null
        val cleaned = trimmed.replace("%", "").replace("$", "")
        // "0" es valido aqui (tarjeta sin usar, tasa 0%); el parser de montos no lo acepta.
        val plain = Dec.parse(cleaned.replace(",", "."))
        if (plain != null && plain.signum() == 0) return BigDecimal.ZERO
        return RecurringAmountParser.parse(cleaned, isMoney, country)
    }

    /** Tasa mensual a guardar: la anual se divide entre 12. */
    fun monthlyRate(text: String, period: InterestPeriod): BigDecimal? {
        val rate = parse(text, isMoney = false) ?: return null
        if (rate.signum() < 0) return null
        return when (period) {
            InterestPeriod.MONTHLY -> rate
            InterestPeriod.ANNUAL -> rate.dividedBy(12).roundedTo(4)
        }
    }

    fun annualRate(monthly: BigDecimal): BigDecimal = (monthly * 12).roundedTo(2)

    fun available(limit: BigDecimal?, used: BigDecimal?): BigDecimal? {
        if (limit == null || limit.signum() <= 0) return null
        return limit.subtract(used ?: BigDecimal.ZERO)
    }

    fun utilization(limit: BigDecimal?, used: BigDecimal?): Double? {
        if (limit == null || limit.signum() <= 0) return null
        return (used ?: BigDecimal.ZERO).dividedBy(limit).toDouble()
    }

    /** "Disponible $1,400 · usas el 30% del cupo". */
    fun summary(limit: BigDecimal?, used: BigDecimal?): String? {
        val available = available(limit, used) ?: return null
        val use = utilization(limit, used) ?: return null
        if (available.signum() < 0) return L("Te pasaste del cupo por %@", FinancialSnapshot.money(available.negate()))
        return L("Disponible %@ · usas el %@ del cupo", FinancialSnapshot.money(available), FinancialSnapshot.percent(use))
    }

    /** "2% al mes (24% al año)". */
    fun rateText(monthly: BigDecimal): String =
        L("%@%% al mes (%@%% al año)", number(monthly), number(annualRate(monthly)))

    private fun number(value: BigDecimal): String = MoneyFormat.number(value, ',', '.', 0, 2, RoundingMode.HALF_EVEN)
}

/** Monto escrito a mano ("52,30", "$52.30", " 1,250.50 ") -> Decimal. */
object RecurringAmountParser {
    /** `isMoney = false` para tasas ("2.5"): en Colombia no se leen como miles. */
    fun parse(text: String, isMoney: Boolean = true, country: AppCountry = AppCountry.current): BigDecimal? {
        var cleaned = text.trimSwift().replace("$", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        if (isMoney && country == AppCountry.COLOMBIA) {
            // Pesos colombianos: "1.500.000" o "1,500,000"; sin centavos.
            val value = AppCountry.parseAmount(cleaned, AppCountry.COLOMBIA) ?: return null
            if (value.signum() <= 0 || value >= BigDecimal("100000000000")) return null
            return value
        }
        val hasComma = cleaned.contains(',')
        val hasDot = cleaned.contains('.')
        if (hasComma && hasDot) {
            // El ultimo separador es el decimal: 1,250.50 o 1.250,50.
            cleaned = if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(",", ".")
            } else {
                cleaned.replace(",", "")
            }
        } else if (hasComma) {
            // "52,30" es decimal; "1,250" (3 cifras despues) es miles.
            val parts = cleaned.split(",").filter { it.isNotEmpty() }
            cleaned = if (parts.size == 2 && parts[1].length == 3) cleaned.replace(",", "") else cleaned.replace(",", ".")
        }
        if (!cleaned.all { it.isSwiftNumber() || it == '.' }) return null
        if (cleaned.count { it == '.' } > 1) return null
        val value = Dec.parse(cleaned) ?: return null
        if (value.signum() <= 0 || value >= BigDecimal(1_000_000)) return null
        return value
    }
}
