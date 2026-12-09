package app.monavi.core

import java.math.BigDecimal

// Port de MonAvi/Core/FinancialSnapshot.swift

/**
 * "Tu foto financiera": un análisis corto y en lenguaje simple de cómo
 * está la persona y un plan de hasta 3 pasos para mejorar. Lógica pura.
 */
data class FinancialSnapshot(
    /** Ingreso fijo del mes que declaró. 0 si no anotó uno. */
    val monthlyIncome: BigDecimal,
    /** Cuentas fijas + suscripciones + otras fijas, por mes. */
    val fixedExpenses: BigDecimal,
    val debts: List<DebtInput>,
    /** Lo que tiene hoy en sus cuentas (sin contar tarjetas ni préstamos). */
    val cash: BigDecimal,
    /** Ahorros e inversiones. */
    val savings: BigDecimal,
    /** Primera meta que escribió, para nombrarla en el plan. */
    val firstGoal: String? = null,
    val hasVariableIncome: Boolean = false,
    /** Lo REAL, sacado de sus movimientos (promedio mensual). */
    val realIncome: BigDecimal? = null,
    val realSpending: BigDecimal? = null,
    /** Cuántos meses de movimientos respaldan lo real (1 a 3). */
    val realMonths: Int = 0,
) {
    constructor(
        monthlyIncome: Int,
        fixedExpenses: Int,
        debts: List<DebtInput>,
        cash: Int,
        savings: Int,
        firstGoal: String? = null,
        hasVariableIncome: Boolean = false,
        realIncome: Int? = null,
        realSpending: Int? = null,
        realMonths: Int = 0,
    ) : this(
        BigDecimal(monthlyIncome), BigDecimal(fixedExpenses), debts, BigDecimal(cash), BigDecimal(savings),
        firstGoal, hasVariableIncome, realIncome?.let { BigDecimal(it) }, realSpending?.let { BigDecimal(it) }, realMonths,
    )

    data class DebtInput(
        val name: String,
        val balance: BigDecimal,
        val creditLimit: BigDecimal? = null,
        val minimumPayment: BigDecimal? = null,
        /** % mensual (ej. 3.5 = 3.5% al mes). */
        val monthlyRate: BigDecimal? = null,
        val isOverdue: Boolean = false,
    )

    /** «Tu salud financiera» (1.1.5): 4 niveles, ordenados del peor al mejor. */
    enum class Health {
        AT_RISK, NEEDS_WORK, ON_TRACK, HEALTHY;

        val id: Int get() = ordinal

        val title: String
            get() = when (this) {
                AT_RISK -> L("En riesgo")
                NEEDS_WORK -> L("Por mejorar")
                ON_TRACK -> L("En camino")
                HEALTHY -> L("Saludable")
            }

        val emoji: String
            get() = when (this) {
                AT_RISK -> "🔴"
                NEEDS_WORK -> "🟠"
                ON_TRACK -> "🟡"
                HEALTHY -> "🟢"
            }

        /** Qué significa el nivel, en una frase. */
        val summary: String
            get() = when (this) {
                AT_RISK -> L("Gastas más de lo que entra o tus deudas pesan demasiado.")
                NEEDS_WORK -> L("Llegas justo y todavía no tienes un colchón para imprevistos.")
                ON_TRACK -> L("Ahorras algo y tus deudas están bajo control.")
                HEALTHY -> L("Ahorras cada mes, tienes fondo de emergencia y pocas deudas.")
            }

        /** El nivel de arriba (null si ya es el mejor). */
        val next: Health? get() = entries.getOrNull(ordinal + 1)
    }

    data class Line(val emoji: String, val text: String) {
        val id: String get() = text
    }

    // MARK: - Números

    /** true si el estudio usa lo que de verdad le entra (sus movimientos). */
    val usesRealData: Boolean get() = realMonths > 0 && (realIncome ?: BigDecimal.ZERO).signum() > 0

    /** El ingreso con el que se calcula todo: el real si hay, si no el declarado. */
    val income: BigDecimal get() = if (usesRealData) (realIncome ?: BigDecimal.ZERO) else monthlyIncome

    val debtPayments: BigDecimal get() = debts.sumOfDecimal { minimum(it) }
    val commitments: BigDecimal get() = fixedExpenses.add(debtPayments)
    val freeMoney: BigDecimal get() = income.subtract(commitments)
    val totalDebt: BigDecimal get() = debts.sumOfDecimal { it.balance }

    val fixedShare: Double? get() = ratio(fixedExpenses, income)
    val commitmentShare: Double? get() = ratio(commitments, income)
    /** Cuánto de lo que gana se va en pagos de deudas (lo sano: < 36%). */
    val paymentShare: Double? get() = if (debtPayments.signum() > 0) ratio(debtPayments, income) else null
    /** Toda la deuda comparada con un mes de ingreso. */
    val debtToIncome: Double? get() = if (totalDebt.signum() > 0) ratio(totalDebt, income) else null

    /** Gasta más de lo que gana (con datos reales): cuánto se sobregira al mes. */
    val overspending: BigDecimal?
        get() {
            if (!usesRealData) return null
            val spending = realSpending ?: return null
            val real = realIncome ?: return null
            if (spending <= real) return null
            return spending.subtract(real).roundedTo(0)
        }

    /** Uso del cupo de todas las tarjetas que tienen cupo anotado. */
    val creditUtilization: Double?
        get() {
            val cards = debts.filter { (it.creditLimit ?: BigDecimal.ZERO).signum() > 0 }
            val limit = cards.sumOfDecimal { it.creditLimit ?: BigDecimal.ZERO }
            return ratio(cards.sumOfDecimal { it.balance }, limit)
        }

    /** Para cuántos meses de pagos fijos alcanza lo que tiene. */
    val emergencyMonths: Double? get() = ratio(cash.add(savings), commitments)

    private fun ratio(part: BigDecimal, whole: BigDecimal): Double? {
        if (whole.signum() <= 0) return null
        return part.dividedBy(whole).toDouble()
    }

    val overdueDebts: List<DebtInput> get() = debts.filter { it.isOverdue }
    /** 3% al mes o más (~43% al año): muy cara. */
    val expensiveDebts: List<DebtInput> get() = debts.filter { (it.monthlyRate ?: BigDecimal.ZERO) >= 3 }

    // MARK: - Nivel de endeudamiento

    enum class DebtLevel {
        NONE, HEALTHY, CAUTION, HIGH, CRITICAL;

        val title: String
            get() = when (this) {
                NONE -> L("Sin deudas")
                HEALTHY -> L("Deuda sana")
                CAUTION -> L("Cuidado")
                HIGH -> L("Te estás sobreendeudando")
                CRITICAL -> L("Sobreendeudado")
            }
    }

    /** Pagos de deuda sobre el ingreso (20/36/50%), deuda en meses de ingreso (1/3/6) y uso del cupo (30/70/90%). */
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

    /** Cuánto tendría que subir su ingreso al mes para que los pagos de deuda queden en 36% o menos. */
    val incomeNeededIncrease: BigDecimal?
        get() {
            if (debtPayments.signum() <= 0) return null
            val needed = (debtPayments * 100).dividedBy(36).roundedTo(0)
            return if (needed > income) needed.subtract(income) else null
        }

    data class Alert(val title: String, val message: String)

    /** Aviso fuerte para Hoy: gasta más de lo que gana o se está sobreendeudando. */
    val debtAlert: Alert?
        get() {
            overspending?.let { over ->
                return Alert(
                    title = L("Estás gastando más de lo que ganas"),
                    message = L(
                        "En %@ gastaste en promedio %@ al mes y te entraron %@: te sobregiras %@ al mes. Si lo cubres con la tarjeta, tu deuda crece cada mes.",
                        periodText, money(realSpending ?: BigDecimal.ZERO), money(realIncome ?: BigDecimal.ZERO), money(over),
                    ),
                )
            }
            if (debtLevel < DebtLevel.HIGH) return null
            val parts = mutableListOf<String>()
            val total = debtToIncome
            if (total != null) {
                parts.add(L("Debes %@, el %@ de lo que ganas en un mes", money(totalDebt), percent(total)))
            } else {
                parts.add(L("Debes %@ y no vemos ingresos para pagarlo", money(totalDebt)))
            }
            paymentShare?.let { payments ->
                parts.add(L("los pagos mínimos se llevan el %@ de tus ingresos (lo sano es menos del 36%%)", percent(payments)))
            }
            var message = parts.joinToString(" y ") + "."
            val increase = incomeNeededIncrease
            message += if (increase != null) {
                L(" Para no sobreendeudarte necesitas aumentar tus ingresos en unos %@ al mes o bajar tus deudas, y no usar más la tarjeta por ahora.", money(increase))
            } else {
                L(" No tomes deuda nueva y usa la tarjeta solo si la pagas completa.")
            }
            return Alert(debtLevel.title, message)
        }

    private val periodText: String
        get() = if (realMonths == 1) L("el último mes") else L("los últimos %@ meses", "$realMonths")

    // MARK: - Diagnóstico

    /** Lo que se gasta al mes: lo real si hay movimientos; si no, los pagos fijos y de deudas. */
    val monthlySpending: BigDecimal
        get() {
            val spending = realSpending
            if (usesRealData && spending != null && spending.signum() > 0) return spending
            return commitments
        }

    /** Parte de lo que entra que queda sin gastar, con movimientos reales. */
    val savingsRate: Double?
        get() {
            if (!usesRealData) return null
            val real = realIncome ?: return null
            val spending = realSpending ?: return null
            return ratio(real.subtract(spending), real)
        }

    /** Para cuántos meses de gastos alcanza lo que hay en cuentas y ahorros. */
    val reserveMonths: Double? get() = ratio(cash.add(savings), monthlySpending)

    /** true si hay con qué medir (al menos un ingreso). */
    val hasEnoughData: Boolean get() = income.signum() > 0

    /** Fondo de emergencia de `months` meses de gastos. */
    fun emergencyGoal(months: Int): BigDecimal = (maxOf(monthlySpending, BigDecimal.ZERO) * months).roundedTo(0)

    private val riskReasons: Boolean
        get() = overdueDebts.isNotEmpty() || overspending != null || (income.signum() > 0 && freeMoney.signum() < 0) ||
            (commitmentShare ?: 0.0) > 0.7 || (creditUtilization ?: 0.0) > 0.7 || debtLevel >= DebtLevel.HIGH

    private val needsWorkReasons: Boolean
        get() = (reserveMonths ?: 0.0) < 1 || (savingsRate?.let { it < 0.05 } ?: false) ||
            debtLevel == DebtLevel.CAUTION || (creditUtilization ?: 0.0) > 0.3 || (commitmentShare ?: 0.0) > 0.5

    private val onTrackReasons: Boolean
        get() = (reserveMonths ?: 0.0) < 3 || (savingsRate ?: 0.0) < 0.1 || expensiveDebts.isNotEmpty()

    /** El nivel: el peor de lo que se mide. */
    val health: Health
        get() = when {
            riskReasons -> Health.AT_RISK
            needsWorkReasons -> Health.NEEDS_WORK
            onTrackReasons -> Health.ON_TRACK
            else -> Health.HEALTHY
        }

    private data class CardUse(val debt: DebtInput, val use: Double, val target: BigDecimal)

    /** La tarjeta con más uso del cupo y cuánto debería deber (30%). */
    private val mostUsedCard: CardUse?
        get() = debts.mapNotNull { debt ->
            val use = utilization(debt) ?: return@mapNotNull null
            val limit = debt.creditLimit ?: return@mapNotNull null
            CardUse(debt, use, (limit * 30).dividedBy(100).roundedTo(0))
        }.maxByOrNull { it.use }

    private val mostExpensiveDebt: DebtInput?
        get() = expensiveDebts.maxByOrNull { it.monthlyRate ?: BigDecimal.ZERO }

    /** Un solo paso: lo que más ayuda a subir al siguiente nivel. */
    val nextStep: Line
        get() = when (health) {
            Health.AT_RISK -> {
                val overdue = overdueDebts.firstOrNull()
                val over = overspending
                val card = mostUsedCard
                when {
                    overdue != null -> Line("⏰", L("Ponte al día con %@. La mora suma intereses y recargos.", overdue.name))
                    over != null -> Line("✂️", L("Gasta %@ menos al mes, o gana eso de más, para dejar de vivir de deuda o de tus ahorros.", money(over)))
                    income.signum() > 0 && freeMoney.signum() < 0 ->
                        Line("✂️", L("Recorta %@ al mes en gastos fijos: tus pagos fijos y de deudas superan lo que te entra.", money(freeMoney.negate())))
                    card != null && card.use > 0.7 ->
                        Line("💳", L("Baja %@ a menos de %@ (30%% del cupo) y no la uses para el día a día.", card.debt.name, money(card.target)))
                    debtLevel >= DebtLevel.HIGH ->
                        Line("🛑", L("No tomes deuda nueva y abona extra a la deuda más cara hasta que los pagos sean menos del 36% de tu ingreso."))
                    else -> Line("🏠", L("Baja tus pagos fijos y de deudas a menos del 70%% de tu ingreso (%@ al mes).", money((income * 7).dividedBy(10).roundedTo(0))))
                }
            }
            Health.NEEDS_WORK -> {
                val rate = savingsRate
                val card = mostUsedCard
                when {
                    (reserveMonths ?: 0.0) < 1 -> {
                        val goal = maxOf(emergencyGoal(1), BigDecimal(100))
                        val missing = maxOf(goal.subtract(cash.add(savings)), BigDecimal.ZERO)
                        Line("🛟", L("Junta %@ de fondo de emergencia, un mes de tus gastos. Te faltan %@.", money(goal), money(missing)))
                    }
                    rate != null && rate < 0.05 -> {
                        val monthly = maxOf((income * 5).dividedBy(100).roundedTo(0), BigDecimal(5))
                        Line("🐷", L("Aparta %@ al mes apenas cobres (el 5%% de lo que te entra), antes de gastar.", money(monthly)))
                    }
                    card != null && card.use > 0.3 ->
                        Line("💳", L("Baja %@ a menos de %@ (30%% del cupo).", card.debt.name, money(card.target)))
                    debtLevel == DebtLevel.CAUTION ->
                        Line("💳", L("Abona extra a tus deudas, empezando por la más cara, y no tomes deuda nueva."))
                    else -> Line("🏠", L("Baja tus gastos fijos a la mitad de tu ingreso (%@ al mes).", money(income.dividedBy(2).roundedTo(0))))
                }
            }
            Health.ON_TRACK -> {
                val expensive = mostExpensiveDebt
                when {
                    !usesRealData -> Line("📝", L("Anota tus ingresos y gastos de un mes para confirmar cuánto ahorras de verdad."))
                    (reserveMonths ?: 0.0) < 3 -> {
                        val goal = emergencyGoal(3)
                        val missing = maxOf(goal.subtract(cash.add(savings)), BigDecimal.ZERO)
                        Line("🛟", L("Completa tu fondo de emergencia: 3 meses de gastos son %@. Te faltan %@.", money(goal), money(missing)))
                    }
                    (savingsRate ?: 0.0) < 0.1 -> {
                        val monthly = maxOf(income.dividedBy(10).roundedTo(0), BigDecimal(5))
                        Line("🐷", L("Sube tu ahorro al 10%% de lo que te entra: %@ al mes, apenas cobres.", money(monthly)))
                    }
                    expensive != null ->
                        Line("🔥", L("Termina de pagar %@: es tu deuda más cara (%@%% al mes).", expensive.name, decimalText(expensive.monthlyRate ?: BigDecimal.ZERO)))
                    else -> Line("🎯", L("Sigue ahorrando cada mes apenas cobres."))
                }
            }
            Health.HEALTHY ->
                Line("🌱", L("Sigue así. Tu próximo reto: llevar tu fondo de emergencia a 6 meses e invertir parte de lo que ahorras."))
        }

    /** Lo que se mide, cada cosa con su propio nivel. */
    data class Indicator(val id: String, val title: String, val value: String, val level: Health)

    val indicators: List<Indicator>
        get() {
            val items = mutableListOf<Indicator>()
            val rate = savingsRate
            if (rate != null) {
                val level = when {
                    rate < 0 -> Health.AT_RISK
                    rate < 0.05 -> Health.NEEDS_WORK
                    rate < 0.1 -> Health.ON_TRACK
                    else -> Health.HEALTHY
                }
                items.add(
                    Indicator(
                        "savings", L("Lo que ahorras"),
                        if (rate < 0) L("Gastas más de lo que entra") else L("%@ de lo que te entra", percent(rate)),
                        level,
                    ),
                )
            } else {
                items.add(Indicator("savings", L("Lo que ahorras"), L("Falta un mes de movimientos"), Health.ON_TRACK))
            }
            val months = reserveMonths ?: 0.0
            items.add(
                Indicator(
                    "reserve", L("Fondo de emergencia"),
                    if (months < 1) L("Menos de un mes de gastos") else L("%@ de gastos", Companion.months(months)),
                    if (months < 1) Health.NEEDS_WORK else if (months < 3) Health.ON_TRACK else Health.HEALTHY,
                ),
            )
            val debtHealth = when (debtLevel) {
                DebtLevel.NONE, DebtLevel.HEALTHY -> if (expensiveDebts.isEmpty()) Health.HEALTHY else Health.ON_TRACK
                DebtLevel.CAUTION -> Health.NEEDS_WORK
                DebtLevel.HIGH, DebtLevel.CRITICAL -> Health.AT_RISK
            }
            items.add(Indicator("debts", L("Deudas"), debtLevel.title, debtHealth))
            return items
        }

    /** De dónde salen los números. */
    val sourceText: String
        get() = if (usesRealData) {
            L("Con tus movimientos reales de %@, tus pagos fijos, deudas y cuentas.", periodText)
        } else {
            L("Con lo que nos contaste. Cuando tengas un mes de movimientos anotados, lo calculamos con tus números reales.")
        }

    /** Lo que se ve en los números, en frases cortas. */
    val observations: List<Line>
        get() {
            val lines = mutableListOf<Line>()
            val real = realIncome
            if (usesRealData && real != null) {
                lines.add(Line("💵", L("Te entran en promedio %@ al mes (lo que anotaste como ingreso).", money(real))))
                if (monthlyIncome.signum() > 0 && real < monthlyIncome.multiply(BigDecimal("0.85"))) {
                    lines.add(Line("📉", L("Es menos que el ingreso fijo que nos dijiste (%@). ¿Te falta anotar algún ingreso?", money(monthlyIncome))))
                }
                realSpending?.let { spending ->
                    val share = ratio(spending, real) ?: 0.0
                    lines.add(Line(if (spending > real) "🔴" else "🧾", L("Gastas en promedio %@ al mes: el %@ de lo que te entra.", money(spending), percent(share))))
                }
            } else if (monthlyIncome.signum() > 0) {
                lines.add(Line("💵", L("Te entran unos %@ al mes de ingreso fijo%@.", money(monthlyIncome), if (hasVariableIncome) ", más lo que varía" else "")))
            } else {
                lines.add(
                    Line(
                        "💵",
                        if (hasVariableIncome) {
                            L("Tus ingresos varían: anota cada entrada para que MonAvi calcule cuánto te entra al mes.")
                        } else {
                            L("No anotaste un ingreso fijo: cuando registres tus ingresos, el análisis se vuelve más preciso.")
                        },
                    ),
                )
            }

            if (income.signum() > 0) {
                val share = fixedShare
                if (share != null && fixedExpenses.signum() > 0) {
                    lines.add(Line("🏠", L("Tus gastos fijos son %@ al mes: el %@ de tu ingreso%@.", money(fixedExpenses), percent(share), if (share > 0.5) " (lo sano es 50% o menos)" else "")))
                }
                if (freeMoney.signum() >= 0) {
                    lines.add(Line("🟢", L("Después de lo fijo y los pagos de deudas te quedan unos %@ al mes.", money(freeMoney))))
                } else {
                    lines.add(Line("🔴", L("Tus pagos fijos y de deudas superan tu ingreso por %@ al mes.", money(freeMoney.negate()))))
                }
            } else if (fixedExpenses.signum() > 0) {
                lines.add(Line("🏠", L("Tus gastos fijos suman %@ al mes.", money(fixedExpenses))))
            }

            if (totalDebt.signum() > 0) {
                val total = debtToIncome
                if (total != null) {
                    lines.add(Line(if (debtLevel >= DebtLevel.HIGH) "🚨" else "📋", L("Debes %@ en total: el %@ de lo que ganas en un mes.", money(totalDebt), percent(total))))
                } else {
                    lines.add(Line("📋", L("Debes %@ en total.", money(totalDebt))))
                }
                paymentShare?.let { payments ->
                    lines.add(
                        Line(
                            if (payments > 0.36) "⚠️" else "💳",
                            L("Los pagos mínimos de tus deudas (%@ al mes) se llevan el %@ de tus ingresos%@.", money(debtPayments), percent(payments), if (payments > 0.36) ": más del 36% es sobreendeudamiento" else ""),
                        ),
                    )
                }
            }

            for (debt in debts) {
                val use = utilization(debt) ?: continue
                val limit = debt.creditLimit ?: continue
                val available = maxOf(limit.subtract(debt.balance), BigDecimal.ZERO)
                lines.add(
                    Line(
                        if (use > 0.3) "⚠️" else "💳",
                        L("%@: debes %@ de %@ de cupo (te quedan %@ disponibles), usas el %@%@.", debt.name, money(debt.balance), money(limit), money(available), percent(use), if (use > 0.3) L("; lo ideal es menos del 30%") else ""),
                    ),
                )
            }
            emergencyMonths?.let { months ->
                if (months >= 1) {
                    lines.add(Line("🛟", L("Con lo que tienes en cuentas y ahorros cubres %@ de pagos fijos.", Companion.months(months))))
                } else {
                    lines.add(Line("🛟", L("Lo que tienes guardado no alcanza para un mes de pagos fijos: todavía no tienes colchón para imprevistos.")))
                }
            }
            return lines
        }

    /** Hasta 3 pasos concretos, del más urgente al menos. */
    val plan: List<Line>
        get() {
            val steps = mutableListOf<Line>()
            overdueDebts.firstOrNull()?.let { overdue ->
                steps.add(Line("⏰", L("Ponte al día con %@. La mora suma intereses y recargos, y afecta tu historial de crédito.", overdue.name)))
            }
            val over = overspending
            if (over != null) {
                steps.add(Line("✂️", L("Deja de sobregirarte: necesitas gastar %@ menos al mes o ganar eso de más. Empieza por lo que no es necesario.", money(over))))
            } else if (income.signum() > 0 && freeMoney.signum() < 0) {
                steps.add(Line("✂️", L("Recorta %@ al mes en gastos fijos: revisa suscripciones que no uses y planes que puedas bajar.", money(freeMoney.negate()))))
            }
            if (debtLevel >= DebtLevel.HIGH) {
                val increase = incomeNeededIncrease
                if (increase != null) {
                    steps.add(Line("📈", L("Para salir del sobreendeudamiento, aumenta tus ingresos en unos %@ al mes (un trabajo extra, ventas) y no tomes deuda nueva.", money(increase))))
                } else {
                    steps.add(Line("🛑", L("No tomes deuda nueva ni uses la tarjeta para gastos del día a día hasta bajar lo que debes.")))
                }
            }
            val sortedByUse = debts.mapNotNull { debt -> utilization(debt)?.let { debt to it } }.sortedByDescending { it.second }
            val top = sortedByUse.firstOrNull()
            val topLimit = top?.first?.creditLimit
            if (top != null && top.second > 0.3 && topLimit != null) {
                val target = (topLimit * 30).dividedBy(100).roundedTo(0)
                steps.add(Line("💳", L("Baja %@ a menos de %@ (30%% del cupo). Mientras tanto, evita usarla para gastos del día a día.", top.first.name, money(target))))
            }
            val expensive = mostExpensiveDebt
            if (expensive != null && steps.size < 3) {
                steps.add(Line("🔥", L("Abona extra a %@ primero: es tu deuda más cara (%@%% al mes).", expensive.name, decimalText(expensive.monthlyRate ?: BigDecimal.ZERO))))
            }
            if ((emergencyMonths ?: 0.0) < 1 && steps.size < 3) {
                val goal = maxOf(commitments, BigDecimal(100)).roundedTo(0)
                val monthly = if (income.signum() > 0 && freeMoney.signum() > 0) {
                    L(" Separa %@ al mes (20%% de lo que te queda libre).", money(maxOf((freeMoney * 20).dividedBy(100).roundedTo(0), BigDecimal(5))))
                } else {
                    ""
                }
                steps.add(Line("🛟", L("Arma un fondo de emergencia de %@, un mes de tus pagos fijos.%@", money(goal), monthly)))
            }
            val share = fixedShare
            if (share != null && share > 0.5 && freeMoney.signum() >= 0 && steps.size < 3) {
                steps.add(Line("🏠", L("Busca bajar tus gastos fijos al 50%% de tu ingreso (%@ al mes).", money(income.dividedBy(2).roundedTo(0)))))
            }
            if (steps.size < 3) {
                if (income.signum() > 0 && freeMoney.signum() > 0 && overspending == null) {
                    val monthly = maxOf((freeMoney * 20).dividedBy(100).roundedTo(0), BigDecimal(5))
                    val goal = firstGoal?.let { L(" para «%@»", it) } ?: ""
                    steps.add(Line("🎯", L("Ahorra %@ al mes%@ apenas te paguen, antes de gastar.", money(monthly), goal)))
                }
                steps.add(Line("📝", L("Anota tus gastos del día en MonAvi (con la voz es un segundo) para ver en qué se va lo variable.")))
            }
            return steps.take(3)
        }

    companion object {
        /** Pago mínimo de cada deuda; si no lo puso, se estima en 3% del saldo. */
        fun minimum(debt: DebtInput): BigDecimal {
            val minimum = debt.minimumPayment
            if (minimum != null && minimum.signum() > 0) return minimum
            return (debt.balance * 3).dividedBy(100).roundedTo(0)
        }

        fun utilization(debt: DebtInput): Double? {
            val limit = debt.creditLimit ?: return null
            if (limit.signum() <= 0) return null
            return debt.balance.dividedBy(limit).toDouble()
        }

        // MARK: - Formato

        /** Moneda del país; sin centavos si el monto es entero o el país no los usa. */
        fun money(value: BigDecimal, country: AppCountry = AppCountry.current): String {
            val rounded = value.roundedTo(2)
            val digits = if (rounded eq rounded.roundedTo(0) || country.fractionDigits == 0) 0 else 2
            return MoneyFormat.format(rounded, country, digits, digits)
        }

        fun money(value: Int): String = money(BigDecimal(value))

        fun percent(value: Double): String = "${(value * 100).swiftRounded().toInt()}%"

        fun months(value: Double): String {
            val whole = Math.floor(value).toInt()
            if (whole >= 12) return L("más de un año")
            return if (whole == 1) L("1 mes") else L("%@ meses", "$whole")
        }

        fun decimalText(value: BigDecimal): String = value.roundedTo(1).swiftDescription().replace(".", ",")
    }
}
