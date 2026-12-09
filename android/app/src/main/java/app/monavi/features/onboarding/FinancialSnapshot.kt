package app.monavi.features.onboarding

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * "Tu foto financiera" (Core/FinancialSnapshot.swift): salud, nivel de
 * deuda, lo que vemos y el plan, con los mismos umbrales y textos.
 * TODO(core): reemplazar por core.FinancialSnapshot.
 */
data class FinancialSnapshot(
    val monthlyIncome: BigDecimal,
    val fixedExpenses: BigDecimal,
    val debts: List<DebtInput>,
    val cash: BigDecimal,
    val savings: BigDecimal,
    val firstGoal: String? = null,
    val hasVariableIncome: Boolean = false,
    val realIncome: BigDecimal? = null,
    val realSpending: BigDecimal? = null,
    val realMonths: Int = 0,
) {
    data class DebtInput(
        val name: String,
        val balance: BigDecimal,
        val creditLimit: BigDecimal? = null,
        val minimumPayment: BigDecimal? = null,
        val monthlyRate: BigDecimal? = null,
        val isOverdue: Boolean = false,
    )

    enum class Health(val title: String, val emoji: String, val summary: String) {
        AT_RISK("En riesgo", "🔴", "Gastas más de lo que entra o tus deudas pesan demasiado."),
        NEEDS_WORK("Por mejorar", "🟠", "Llegas justo y todavía no tienes un colchón para imprevistos."),
        ON_TRACK("En camino", "🟡", "Ahorras algo y tus deudas están bajo control."),
        HEALTHY("Saludable", "🟢", "Ahorras cada mes, tienes fondo de emergencia y pocas deudas.");

        val next: Health? get() = entries.getOrNull(ordinal + 1)
    }

    data class Line(val emoji: String, val text: String) {
        val id: String get() = text
    }

    enum class DebtLevel(val title: String) {
        NONE("Sin deudas"),
        HEALTHY("Deuda sana"),
        CAUTION("Cuidado"),
        HIGH("Te estás sobreendeudando"),
        CRITICAL("Sobreendeudado"),
    }

    data class Alert(val title: String, val message: String)

    data class Indicator(val id: String, val title: String, val value: String, val level: Health)

    private val zero get() = BigDecimal.ZERO

    val usesRealData: Boolean get() = realMonths > 0 && (realIncome ?: zero).signum() > 0
    val income: BigDecimal get() = if (usesRealData) realIncome ?: zero else monthlyIncome
    val debtPayments: BigDecimal get() = debts.fold(zero) { acc, d -> acc + minimum(d) }
    val commitments: BigDecimal get() = fixedExpenses + debtPayments
    val freeMoney: BigDecimal get() = income - commitments
    val totalDebt: BigDecimal get() = debts.fold(zero) { acc, d -> acc + d.balance }
    val fixedShare: Double? get() = ratio(fixedExpenses, income)
    val commitmentShare: Double? get() = ratio(commitments, income)
    val paymentShare: Double? get() = if (debtPayments.signum() > 0) ratio(debtPayments, income) else null
    val debtToIncome: Double? get() = if (totalDebt.signum() > 0) ratio(totalDebt, income) else null

    val overspending: BigDecimal?
        get() {
            val spending = realSpending ?: return null
            val real = realIncome ?: return null
            if (!usesRealData || spending <= real) return null
            return (spending - real).roundedTo(0)
        }

    val creditUtilization: Double?
        get() {
            val cards = debts.filter { (it.creditLimit ?: zero).signum() > 0 }
            val limit = cards.fold(zero) { acc, d -> acc + (d.creditLimit ?: zero) }
            return ratio(cards.fold(zero) { acc, d -> acc + d.balance }, limit)
        }

    val emergencyMonths: Double? get() = ratio(cash + savings, commitments)
    val overdueDebts: List<DebtInput> get() = debts.filter { it.isOverdue }
    val expensiveDebts: List<DebtInput> get() = debts.filter { (it.monthlyRate ?: zero) >= BigDecimal(3) }

    val debtLevel: DebtLevel
        get() {
            if (totalDebt.signum() <= 0) return DebtLevel.NONE
            val payments = paymentShare ?: 0.0
            val total = debtToIncome ?: 0.0
            val use = creditUtilization ?: 0.0
            val noIncome = income.signum() <= 0
            if (payments > 0.5 || total > 6 || use > 0.9 || (overspending != null && total > 1)) return DebtLevel.CRITICAL
            if (payments > 0.36 || total > 3 || use > 0.7 || (noIncome && totalDebt.signum() > 0)) return DebtLevel.HIGH
            if (payments > 0.2 || total > 1 || use > 0.3) return DebtLevel.CAUTION
            return DebtLevel.HEALTHY
        }

    val incomeNeededIncrease: BigDecimal?
        get() {
            if (debtPayments.signum() <= 0) return null
            val needed = debtPayments.mul(100).dv(36).roundedTo(0)
            return if (needed > income) needed - income else null
        }

    private fun monthsPhrase(): String = if (realMonths == 1) "el último mes" else "los últimos $realMonths meses"

    val debtAlert: Alert?
        get() {
            overspending?.let { over ->
                return Alert(
                    "Estás gastando más de lo que ganas",
                    "En ${monthsPhrase()} gastaste en promedio ${money(realSpending ?: zero)} al mes y te entraron ${money(realIncome ?: zero)}: te sobregiras ${money(over)} al mes. Si lo cubres con la tarjeta, tu deuda crece cada mes.",
                )
            }
            if (debtLevel < DebtLevel.HIGH) return null
            val parts = mutableListOf<String>()
            val total = debtToIncome
            parts += if (total != null) {
                "Debes ${money(totalDebt)}, el ${percent(total)} de lo que ganas en un mes"
            } else {
                "Debes ${money(totalDebt)} y no vemos ingresos para pagarlo"
            }
            paymentShare?.let { parts += "los pagos mínimos se llevan el ${percent(it)} de tus ingresos (lo sano es menos del 36%)" }
            var message = parts.joinToString(" y ") + "."
            val increase = incomeNeededIncrease
            message += if (increase != null) {
                " Para no sobreendeudarte necesitas aumentar tus ingresos en unos ${money(increase)} al mes o bajar tus deudas, y no usar más la tarjeta por ahora."
            } else {
                " No tomes deuda nueva y usa la tarjeta solo si la pagas completa."
            }
            return Alert(debtLevel.title, message)
        }

    val monthlySpending: BigDecimal
        get() {
            val spending = realSpending
            if (usesRealData && spending != null && spending.signum() > 0) return spending
            return commitments
        }

    val savingsRate: Double?
        get() {
            val real = realIncome ?: return null
            val spending = realSpending ?: return null
            if (!usesRealData) return null
            return ratio(real - spending, real)
        }

    val reserveMonths: Double? get() = ratio(cash + savings, monthlySpending)
    val hasEnoughData: Boolean get() = income.signum() > 0

    fun emergencyGoal(months: Int): BigDecimal = maxOf(monthlySpending, zero).mul(months).roundedTo(0)

    private val riskReasons: Boolean
        get() = overdueDebts.isNotEmpty() || overspending != null || (income.signum() > 0 && freeMoney.signum() < 0) ||
            (commitmentShare ?: 0.0) > 0.7 || (creditUtilization ?: 0.0) > 0.7 || debtLevel >= DebtLevel.HIGH

    private val needsWorkReasons: Boolean
        get() = (reserveMonths ?: 0.0) < 1 || (savingsRate?.let { it < 0.05 } ?: false) ||
            debtLevel == DebtLevel.CAUTION || (creditUtilization ?: 0.0) > 0.3 || (commitmentShare ?: 0.0) > 0.5

    private val onTrackReasons: Boolean
        get() = (reserveMonths ?: 0.0) < 3 || (savingsRate ?: 0.0) < 0.1 || expensiveDebts.isNotEmpty()

    val health: Health
        get() = when {
            riskReasons -> Health.AT_RISK
            needsWorkReasons -> Health.NEEDS_WORK
            onTrackReasons -> Health.ON_TRACK
            else -> Health.HEALTHY
        }

    private data class CardUse(val debt: DebtInput, val use: Double, val target: BigDecimal)

    private val mostUsedCard: CardUse?
        get() = debts.mapNotNull { d ->
            val use = utilization(d) ?: return@mapNotNull null
            val limit = d.creditLimit ?: return@mapNotNull null
            CardUse(d, use, limit.mul(30).dv(100).roundedTo(0))
        }.maxByOrNull { it.use }

    private fun mostExpensive(): DebtInput? = expensiveDebts.maxByOrNull { it.monthlyRate ?: zero }

    val nextStep: Line
        get() = when (health) {
            Health.AT_RISK -> {
                val overdue = overdueDebts.firstOrNull()
                val over = overspending
                val card = mostUsedCard
                when {
                    overdue != null -> Line("⏰", "Ponte al día con ${overdue.name}. La mora suma intereses y recargos.")
                    over != null -> Line("✂️", "Gasta ${money(over)} menos al mes, o gana eso de más, para dejar de vivir de deuda o de tus ahorros.")
                    income.signum() > 0 && freeMoney.signum() < 0 ->
                        Line("✂️", "Recorta ${money(freeMoney.negate())} al mes en gastos fijos: tus pagos fijos y de deudas superan lo que te entra.")
                    card != null && card.use > 0.7 ->
                        Line("💳", "Baja ${card.debt.name} a menos de ${money(card.target)} (30% del cupo) y no la uses para el día a día.")
                    debtLevel >= DebtLevel.HIGH ->
                        Line("🛑", "No tomes deuda nueva y abona extra a la deuda más cara hasta que los pagos sean menos del 36% de tu ingreso.")
                    else -> Line("🏠", "Baja tus pagos fijos y de deudas a menos del 70% de tu ingreso (${money(income.mul(7).dv(10).roundedTo(0))} al mes).")
                }
            }
            Health.NEEDS_WORK -> {
                val rate = savingsRate
                val card = mostUsedCard
                when {
                    (reserveMonths ?: 0.0) < 1 -> {
                        val goal = maxOf(emergencyGoal(1), BigDecimal(100))
                        val missing = maxOf(goal - (cash + savings), zero)
                        Line("🛟", "Junta ${money(goal)} de fondo de emergencia, un mes de tus gastos. Te faltan ${money(missing)}.")
                    }
                    rate != null && rate < 0.05 -> {
                        val monthly = maxOf(income.mul(5).dv(100).roundedTo(0), BigDecimal(5))
                        Line("🐷", "Aparta ${money(monthly)} al mes apenas cobres (el 5% de lo que te entra), antes de gastar.")
                    }
                    card != null && card.use > 0.3 -> Line("💳", "Baja ${card.debt.name} a menos de ${money(card.target)} (30% del cupo).")
                    debtLevel == DebtLevel.CAUTION -> Line("💳", "Abona extra a tus deudas, empezando por la más cara, y no tomes deuda nueva.")
                    else -> Line("🏠", "Baja tus gastos fijos a la mitad de tu ingreso (${money(income.dv(2).roundedTo(0))} al mes).")
                }
            }
            Health.ON_TRACK -> {
                val expensive = mostExpensive()
                when {
                    !usesRealData -> Line("📝", "Anota tus ingresos y gastos de un mes para confirmar cuánto ahorras de verdad.")
                    (reserveMonths ?: 0.0) < 3 -> {
                        val goal = emergencyGoal(3)
                        val missing = maxOf(goal - (cash + savings), zero)
                        Line("🛟", "Completa tu fondo de emergencia: 3 meses de gastos son ${money(goal)}. Te faltan ${money(missing)}.")
                    }
                    (savingsRate ?: 0.0) < 0.1 -> {
                        val monthly = maxOf(income.dv(10).roundedTo(0), BigDecimal(5))
                        Line("🐷", "Sube tu ahorro al 10% de lo que te entra: ${money(monthly)} al mes, apenas cobres.")
                    }
                    expensive != null ->
                        Line("🔥", "Termina de pagar ${expensive.name}: es tu deuda más cara (${decimalText(expensive.monthlyRate ?: zero)}% al mes).")
                    else -> Line("🎯", "Sigue ahorrando cada mes apenas cobres.")
                }
            }
            Health.HEALTHY -> Line("🌱", "Sigue así. Tu próximo reto: llevar tu fondo de emergencia a 6 meses e invertir parte de lo que ahorras.")
        }

    val indicators: List<Indicator>
        get() {
            val items = mutableListOf<Indicator>()
            val rate = savingsRate
            items += if (rate != null) {
                val level = when {
                    rate < 0 -> Health.AT_RISK
                    rate < 0.05 -> Health.NEEDS_WORK
                    rate < 0.1 -> Health.ON_TRACK
                    else -> Health.HEALTHY
                }
                Indicator("savings", "Lo que ahorras", if (rate < 0) "Gastas más de lo que entra" else "${percent(rate)} de lo que te entra", level)
            } else {
                Indicator("savings", "Lo que ahorras", "Falta un mes de movimientos", Health.ON_TRACK)
            }
            val months = reserveMonths ?: 0.0
            items += Indicator(
                "reserve",
                "Fondo de emergencia",
                if (months < 1) "Menos de un mes de gastos" else "${months(months)} de gastos",
                if (months < 1) Health.NEEDS_WORK else if (months < 3) Health.ON_TRACK else Health.HEALTHY,
            )
            val debtHealth = when (debtLevel) {
                DebtLevel.NONE, DebtLevel.HEALTHY -> if (expensiveDebts.isEmpty()) Health.HEALTHY else Health.ON_TRACK
                DebtLevel.CAUTION -> Health.NEEDS_WORK
                DebtLevel.HIGH, DebtLevel.CRITICAL -> Health.AT_RISK
            }
            items += Indicator("debts", "Deudas", debtLevel.title, debtHealth)
            return items
        }

    val sourceText: String
        get() = if (usesRealData) {
            "Con tus movimientos reales de ${monthsPhrase()}, tus pagos fijos, deudas y cuentas."
        } else {
            "Con lo que nos contaste. Cuando tengas un mes de movimientos anotados, lo calculamos con tus números reales."
        }

    val observations: List<Line>
        get() {
            val lines = mutableListOf<Line>()
            val real = realIncome
            if (usesRealData && real != null) {
                lines += Line("💵", "Te entran en promedio ${money(real)} al mes (lo que anotaste como ingreso).")
                if (monthlyIncome.signum() > 0 && real < monthlyIncome.multiply(BigDecimal("0.85"))) {
                    lines += Line("📉", "Es menos que el ingreso fijo que nos dijiste (${money(monthlyIncome)}). ¿Te falta anotar algún ingreso?")
                }
                realSpending?.let { spending ->
                    val share = ratio(spending, real) ?: 0.0
                    lines += Line(if (spending > real) "🔴" else "🧾", "Gastas en promedio ${money(spending)} al mes: el ${percent(share)} de lo que te entra.")
                }
            } else if (monthlyIncome.signum() > 0) {
                lines += Line("💵", "Te entran unos ${money(monthlyIncome)} al mes de ingreso fijo${if (hasVariableIncome) ", más lo que varía" else ""}.")
            } else {
                lines += Line(
                    "💵",
                    if (hasVariableIncome) {
                        "Tus ingresos varían: anota cada entrada para que MonAvi calcule cuánto te entra al mes."
                    } else {
                        "No anotaste un ingreso fijo: cuando registres tus ingresos, el análisis se vuelve más preciso."
                    },
                )
            }
            if (income.signum() > 0) {
                val share = fixedShare
                if (share != null && fixedExpenses.signum() > 0) {
                    lines += Line("🏠", "Tus gastos fijos son ${money(fixedExpenses)} al mes: el ${percent(share)} de tu ingreso${if (share > 0.5) " (lo sano es 50% o menos)" else ""}.")
                }
                lines += if (freeMoney.signum() >= 0) {
                    Line("🟢", "Después de lo fijo y los pagos de deudas te quedan unos ${money(freeMoney)} al mes.")
                } else {
                    Line("🔴", "Tus pagos fijos y de deudas superan tu ingreso por ${money(freeMoney.negate())} al mes.")
                }
            } else if (fixedExpenses.signum() > 0) {
                lines += Line("🏠", "Tus gastos fijos suman ${money(fixedExpenses)} al mes.")
            }
            if (totalDebt.signum() > 0) {
                val total = debtToIncome
                lines += if (total != null) {
                    Line(if (debtLevel >= DebtLevel.HIGH) "🚨" else "📋", "Debes ${money(totalDebt)} en total: el ${percent(total)} de lo que ganas en un mes.")
                } else {
                    Line("📋", "Debes ${money(totalDebt)} en total.")
                }
                paymentShare?.let { payments ->
                    lines += Line(
                        if (payments > 0.36) "⚠️" else "💳",
                        "Los pagos mínimos de tus deudas (${money(debtPayments)} al mes) se llevan el ${percent(payments)} de tus ingresos${if (payments > 0.36) ": más del 36% es sobreendeudamiento" else ""}.",
                    )
                }
            }
            for (debt in debts) {
                val use = utilization(debt) ?: continue
                val limit = debt.creditLimit ?: continue
                val available = maxOf(limit - debt.balance, zero)
                lines += Line(
                    if (use > 0.3) "⚠️" else "💳",
                    "${debt.name}: debes ${money(debt.balance)} de ${money(limit)} de cupo (te quedan ${money(available)} disponibles), usas el ${percent(use)}${if (use > 0.3) "; lo ideal es menos del 30%" else ""}.",
                )
            }
            emergencyMonths?.let { months ->
                lines += if (months >= 1) {
                    Line("🛟", "Con lo que tienes en cuentas y ahorros cubres ${months(months)} de pagos fijos.")
                } else {
                    Line("🛟", "Lo que tienes guardado no alcanza para un mes de pagos fijos: todavía no tienes colchón para imprevistos.")
                }
            }
            return lines
        }

    val plan: List<Line>
        get() {
            val steps = mutableListOf<Line>()
            overdueDebts.firstOrNull()?.let {
                steps += Line("⏰", "Ponte al día con ${it.name}. La mora suma intereses y recargos, y afecta tu historial de crédito.")
            }
            val over = overspending
            if (over != null) {
                steps += Line("✂️", "Deja de sobregirarte: necesitas gastar ${money(over)} menos al mes o ganar eso de más. Empieza por lo que no es necesario.")
            } else if (income.signum() > 0 && freeMoney.signum() < 0) {
                steps += Line("✂️", "Recorta ${money(freeMoney.negate())} al mes en gastos fijos: revisa suscripciones que no uses y planes que puedas bajar.")
            }
            if (debtLevel >= DebtLevel.HIGH) {
                val increase = incomeNeededIncrease
                steps += if (increase != null) {
                    Line("📈", "Para salir del sobreendeudamiento, aumenta tus ingresos en unos ${money(increase)} al mes (un trabajo extra, ventas) y no tomes deuda nueva.")
                } else {
                    Line("🛑", "No tomes deuda nueva ni uses la tarjeta para gastos del día a día hasta bajar lo que debes.")
                }
            }
            val top = debts.mapNotNull { d -> utilization(d)?.let { d to it } }.maxByOrNull { it.second }
            val topLimit = top?.first?.creditLimit
            if (top != null && top.second > 0.3 && topLimit != null) {
                val target = topLimit.mul(30).dv(100).roundedTo(0)
                steps += Line("💳", "Baja ${top.first.name} a menos de ${money(target)} (30% del cupo). Mientras tanto, evita usarla para gastos del día a día.")
            }
            val expensive = mostExpensive()
            if (expensive != null && steps.size < 3) {
                steps += Line("🔥", "Abona extra a ${expensive.name} primero: es tu deuda más cara (${decimalText(expensive.monthlyRate ?: zero)}% al mes).")
            }
            if ((emergencyMonths ?: 0.0) < 1 && steps.size < 3) {
                val goal = maxOf(commitments, BigDecimal(100)).roundedTo(0)
                val monthly = if (income.signum() > 0 && freeMoney.signum() > 0) {
                    " Separa ${money(maxOf(freeMoney.mul(20).dv(100).roundedTo(0), BigDecimal(5)))} al mes (20% de lo que te queda libre)."
                } else {
                    ""
                }
                steps += Line("🛟", "Arma un fondo de emergencia de ${money(goal)}, un mes de tus pagos fijos.$monthly")
            }
            val share = fixedShare
            if (share != null && share > 0.5 && freeMoney.signum() >= 0 && steps.size < 3) {
                steps += Line("🏠", "Busca bajar tus gastos fijos al 50% de tu ingreso (${money(income.dv(2).roundedTo(0))} al mes).")
            }
            if (steps.size < 3) {
                if (income.signum() > 0 && freeMoney.signum() > 0 && overspending == null) {
                    val monthly = maxOf(freeMoney.mul(20).dv(100).roundedTo(0), BigDecimal(5))
                    val goal = firstGoal?.let { " para «$it»" } ?: ""
                    steps += Line("🎯", "Ahorra ${money(monthly)} al mes$goal apenas te paguen, antes de gastar.")
                }
                steps += Line("📝", "Anota tus gastos del día en MonAvi (con la voz es un segundo) para ver en qué se va lo variable.")
            }
            return steps.take(3)
        }

    companion object {
        /** Sin mínimo escrito, el 3 % del saldo. */
        fun minimum(debt: DebtInput): BigDecimal {
            val min = debt.minimumPayment
            if (min != null && min.signum() > 0) return min
            return debt.balance.mul(3).dv(100).roundedTo(0)
        }

        fun utilization(debt: DebtInput): Double? {
            val limit = debt.creditLimit ?: return null
            if (limit.signum() <= 0) return null
            return debt.balance.dv(limit).toDouble()
        }

        /** "$1,250" o "$1,250.50" (sin centavos si es exacto). */
        fun money(value: BigDecimal): String {
            val country = AppCountryLocal.current
            val format = NumberFormat.getCurrencyInstance(country.formatLocale)
            format.currency = Currency.getInstance(country.currencyCode)
            val rounded = value.roundedTo(2)
            val digits = if (rounded.compareTo(rounded.roundedTo(0)) == 0 || country.fractionDigits == 0) 0 else 2
            format.maximumFractionDigits = digits
            format.minimumFractionDigits = digits
            return format.format(rounded)
        }

        fun percent(value: Double): String = "${(value * 100).roundToInt()}%"

        fun months(value: Double): String {
            val whole = floor(value).toInt()
            if (whole >= 12) return "más de un año"
            return if (whole == 1) "1 mes" else "$whole meses"
        }

        fun decimalText(value: BigDecimal): String = value.roundedTo(1).stripTrailingZeros().toPlainString().replace(".", ",")
    }
}
