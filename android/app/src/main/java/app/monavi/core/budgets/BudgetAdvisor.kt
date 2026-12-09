package app.monavi.core.budgets

import app.monavi.core.AppCountry
import app.monavi.core.CategoryDisplay
import app.monavi.core.L
import app.monavi.core.MoneyFormat
import app.monavi.core.dividedBy
import app.monavi.core.roundedTo
import app.monavi.core.sumDecimal
import app.monavi.core.times
import app.monavi.data.model.Budget
import app.monavi.data.model.BudgetPeriod
import app.monavi.data.model.TransactionCategory
import java.math.BigDecimal
import java.math.RoundingMode

// Port de BudgetAdvice / BudgetAdvisor (MonAvi/Features/Budgets/BudgetRecommender.swift)

/**
 * Al subir un presupuesto, si el grupo pasa de lo recomendado, sugiere bajar
 * otro del mismo grupo; al bajarlo, impulsa a mandar la diferencia al ahorro.
 */
data class BudgetAdvice(
    val tone: Tone,
    val message: String,
    /** Otro presupuesto del mismo grupo que conviene bajar, y cuanto (en su periodo). */
    val lowerBudgetId: String?,
    val lowerBy: BigDecimal,
) {
    enum class Tone { GOOD, CAUTION, SAVE }
}

object BudgetAdvisor {
    val unit: BigDecimal get() = if (AppCountry.current == AppCountry.COLOMBIA) BigDecimal(10_000) else BigDecimal(5)

    fun monthly(amount: BigDecimal, period: BudgetPeriod): BigDecimal =
        if (period == BudgetPeriod.WEEKLY) (amount * 52).dividedBy(12).roundedTo(2) else amount

    fun monthly(budget: Budget): BigDecimal = monthly(budget.limitAmount, budget.period)

    /** Redondea a la unidad entera (5, o 10 000 en Colombia). `.up` = CEILING, `.down` = FLOOR. */
    fun round(value: BigDecimal, mode: RoundingMode): BigDecimal {
        if (value.signum() <= 0) return BigDecimal.ZERO
        return value.dividedBy(unit).setScale(0, mode).multiply(unit)
    }

    /** Lo comprometido cada mes sin presupuesto: minimos de deudas y pagos fijos de categorias sin presupuesto. */
    fun committed(plan: BudgetPlanContext, budgetCategories: Set<String>): Map<BudgetRecommender.Group, BigDecimal> {
        val result = LinkedHashMap<BudgetRecommender.Group, BigDecimal>()
        if (plan.debtMinimums.signum() > 0) {
            result[BudgetRecommender.Group.BASICS] = (result[BudgetRecommender.Group.BASICS] ?: BigDecimal.ZERO) + plan.debtMinimums
        }
        for ((key, amount) in plan.fixedByCategory) {
            if (amount.signum() <= 0 || key in budgetCategories || key in BudgetRecommender.notBudgeted) continue
            val group = BudgetRecommender.group(key) ?: continue
            result[group] = (result[group] ?: BigDecimal.ZERO) + amount
        }
        return result
    }

    /**
     * @param others los demas presupuestos de la persona (sin el que se edita).
     * @param oldLimit 0 si es un presupuesto nuevo.
     */
    fun advice(
        category: String,
        period: BudgetPeriod,
        oldLimit: BigDecimal,
        newLimit: BigDecimal,
        others: List<Budget>,
        plan: BudgetPlanContext,
    ): BudgetAdvice? {
        val income = plan.income
        if (income.signum() <= 0 || newLimit.signum() <= 0) return null
        val group = BudgetRecommender.group(category) ?: return null
        val newMonthly = monthly(newLimit, period)
        val oldMonthly = monthly(oldLimit, period)
        val committedByGroup = committed(plan, (others.map { it.category } + category).toSet())
        val sameGroup = others.filter { BudgetRecommender.group(it.category) == group }
        val groupTotal = sameGroup.map { monthly(it) }.sumDecimal() + newMonthly + (committedByGroup[group] ?: BigDecimal.ZERO)
        val cap = BudgetRecommender.cap(group, income)
        val budgeted = others.filter { BudgetRecommender.group(it.category) != null }.map { monthly(it) }.sumDecimal() +
            newMonthly + committedByGroup.values.toList().sumDecimal()
        val toSave = income - budgeted
        val saveShare = toSave.dividedBy(income)
        val money: (BigDecimal) -> String = { MoneyFormat.appCurrency(it) }
        val pct = BudgetRecommender::percentText

        if (newMonthly > oldMonthly) {
            if (groupTotal > cap) {
                val excess = groupTotal - cap
                // Se sugiere bajar el mas grande que no sea un pago fijo, sin dejarlo en cero.
                val candidates = sameGroup.filter {
                    monthly(it) > unit && (plan.fixedByCategory[it.category] ?: BigDecimal.ZERO).signum() == 0
                }
                val biggest = candidates.maxByOrNull { monthly(it) }
                if (biggest != null) {
                    val byMonthly = minOf(excess, monthly(biggest) - unit)
                    val inPeriod = if (biggest.period == BudgetPeriod.WEEKLY) (byMonthly * 12).dividedBy(52) else byMonthly
                    val byInPeriod = minOf(round(inPeriod, RoundingMode.CEILING), biggest.limitAmount - unit)
                    if (byInPeriod.signum() > 0) {
                        return BudgetAdvice(
                            BudgetAdvice.Tone.CAUTION,
                            L(
                                "Con este cambio, «%@» suma %@ al mes, más del %@ recomendado (%@). Para cuidar tus finanzas, baja %@ en %@.",
                                group.title, money(groupTotal), BudgetRecommender.capPercent(group), money(cap),
                                money(byInPeriod), CategoryDisplay.label(biggest.category),
                            ),
                            biggest.id,
                            byInPeriod,
                        )
                    }
                }
                return BudgetAdvice(
                    BudgetAdvice.Tone.CAUTION,
                    L(
                        "Con este presupuesto, «%@» pasa del %@ recomendado (%@ al mes). Lo recomendado es mantenerlo dentro de ese límite y ahorrar la diferencia.",
                        group.title, BudgetRecommender.capPercent(group), money(cap),
                    ),
                    null,
                    BigDecimal.ZERO,
                )
            }
            if (toSave.signum() < 0) {
                return BudgetAdvice(
                    BudgetAdvice.Tone.CAUTION,
                    L("Tus presupuestos ya suman más de lo que te entra (%@ al mes). Baja alguno para que te quede algo para ahorrar.", money(income)),
                    null,
                    BigDecimal.ZERO,
                )
            }
            if (saveShare < BudgetRecommender.savingsShare + BudgetRecommender.investShare) {
                return BudgetAdvice(
                    BudgetAdvice.Tone.CAUTION,
                    L(
                        "Sigues dentro de lo recomendado para «%@», pero para ahorrar e invertir te quedan %@ al mes (%@). Lo ideal es apartar el 20 %%.",
                        group.title, money(toSave), pct(saveShare),
                    ),
                    null,
                    BigDecimal.ZERO,
                )
            }
            return BudgetAdvice(
                BudgetAdvice.Tone.GOOD,
                L(
                    "Vas bien: «%@» suma %@ de %@ recomendados, y te quedan %@ al mes para ahorrar e invertir.",
                    group.title, money(groupTotal), money(cap), money(toSave),
                ),
                null,
                BigDecimal.ZERO,
            )
        }
        if (newMonthly < oldMonthly) {
            val freed = oldMonthly - newMonthly
            return BudgetAdvice(
                BudgetAdvice.Tone.SAVE,
                L(
                    "Liberaste %@ al mes. Mándalos a tu ahorro apenas te paguen: así apartas %@ al mes (%@ de lo que te entra).",
                    money(freed), money(maxOf(toSave, BigDecimal.ZERO)), pct(maxOf(saveShare, BigDecimal.ZERO)),
                ),
                null,
                BigDecimal.ZERO,
            )
        }
        return null
    }

    /**
     * Cuanto conviene ponerle a una categoria nueva (al mes): el monto del
     * recomendado si es fija, sin pasar de lo que le queda libre a su grupo;
     * si es propia, lo que le queda libre.
     */
    fun recommendedMonthly(category: String, plan: BudgetPlanContext, existing: List<Budget>): BigDecimal? {
        if (plan.income.signum() <= 0) return null
        val group = BudgetRecommender.group(category) ?: return null
        val others = existing.filter { it.category != category }
        val committedByGroup = committed(plan, (others.map { it.category } + category).toSet())
        val used = others.filter { BudgetRecommender.group(it.category) == group }.map { monthly(it) }.sumDecimal() +
            (committedByGroup[group] ?: BigDecimal.ZERO)
        val room = round(BudgetRecommender.cap(group, plan.income) - used, RoundingMode.FLOOR)
        if (room.signum() <= 0) return null
        if (TransactionCategory.fromRaw(category) != null) {
            val recommendation = BudgetRecommender.recommend(plan.income, plan.fixedByCategory, plan.debtMinimums, unit)
            val line = recommendation.lines.firstOrNull { it.id == category }
            if (line != null && line.amount.signum() > 0) return minOf(line.amount, room)
        }
        return room
    }
}
