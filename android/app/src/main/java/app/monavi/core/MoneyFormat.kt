package app.monavi.core

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Formato de montos como lo hace iOS con ICU:
 * - Panamá (`es_US`, USD): "$3,480.00", negativo "-$3,480.00".
 * - Colombia (`es_CO`, COP): "$ 50.000" (espacio duro U+00A0), sin centavos.
 * Redondeo del formateador: a la par (ICU / NumberFormatter por defecto).
 */
object MoneyFormat {
    const val NBSP = ' '

    /** `value.formatted(.appCurrency)`: con los decimales del país. */
    fun appCurrency(value: BigDecimal, country: AppCountry = AppCountry.current): String =
        format(value, country, country.fractionDigits, country.fractionDigits)

    fun appCurrency(value: Double, country: AppCountry = AppCountry.current): String =
        appCurrency(Dec.fromDouble(value), country)

    fun appCurrency(value: Int, country: AppCountry = AppCountry.current): String =
        appCurrency(BigDecimal(value), country)

    /** Moneda del país con `minFraction...maxFraction` decimales. */
    fun format(
        value: BigDecimal,
        country: AppCountry,
        minFraction: Int,
        maxFraction: Int,
        mode: RoundingMode = RoundingMode.HALF_EVEN,
    ): String {
        val (group, decimal, prefix) = when (country) {
            AppCountry.PANAMA -> Triple(',', '.', "$")
            AppCountry.COLOMBIA -> Triple('.', ',', "$$NBSP")
        }
        return prefixed(number(value, group, decimal, minFraction, maxFraction, mode), prefix, value)
    }

    /** USD con locale en_US/es_US ("$1,234.50"), sea cual sea el país. */
    fun usd(value: BigDecimal, minFraction: Int = 2, maxFraction: Int = 2, mode: RoundingMode = RoundingMode.HALF_EVEN): String =
        prefixed(number(value, ',', '.', minFraction, maxFraction, mode), "$", value)

    private fun prefixed(body: String, prefix: String, value: BigDecimal): String {
        val negative = body.startsWith("-")
        val digits = body.removePrefix("-")
        val isZero = digits.all { it == '0' || it == ',' || it == '.' }
        return if (negative && !isZero) "-$prefix$digits" else "$prefix$digits"
    }

    /** Numero con separador de miles y entre `min` y `max` decimales. */
    fun number(value: BigDecimal, group: Char, decimal: Char, minFraction: Int, maxFraction: Int, mode: RoundingMode): String {
        val rounded = value.setScale(maxFraction, mode)
        var plain = rounded.abs().toPlainString()
        var fraction = ""
        val dot = plain.indexOf('.')
        if (dot >= 0) {
            fraction = plain.substring(dot + 1)
            plain = plain.substring(0, dot)
        }
        while (fraction.length > minFraction && fraction.endsWith("0")) fraction = fraction.dropLast(1)
        val grouped = StringBuilder()
        for ((index, c) in plain.withIndex()) {
            if (index > 0 && (plain.length - index) % 3 == 0) grouped.append(group)
            grouped.append(c)
        }
        val sign = if (rounded.signum() < 0) "-" else ""
        return sign + grouped + if (fraction.isEmpty()) "" else "$decimal$fraction"
    }
}
