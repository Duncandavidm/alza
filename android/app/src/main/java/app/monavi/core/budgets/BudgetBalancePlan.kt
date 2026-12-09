package app.monavi.core.budgets

import app.monavi.core.L
import app.monavi.core.MoneyFormat
import app.monavi.core.dividedBy
import app.monavi.core.roundedTo
import app.monavi.core.sumDecimal
import app.monavi.core.times
import app.monavi.data.model.TransactionCategory
import java.math.BigDecimal

// Port de BudgetBalancePlan (MonAvi/Features/Budgets/BudgetRecommender.swift)

/**
 * Plan para equilibrarte (1.1.3): cuando el dinero no alcanza (o lo basico
 * pasa del 60 %), pasos concretos con sus numeros.
 */
data class BudgetBalancePlan(
    /** Lo que falta al mes para cubrir lo basico, los fijos y los minimos (0 si alcanza pero apretado). */
    val gap: BigDecimal,
    val steps: List<Step>,
) {
    enum class Action { DEBTS, FIXED_PAYMENTS }

    data class Step(val id: Int, val emoji: String, val text: String, val action: Action? = null)

    companion object {
        /** null si el presupuesto ya esta sano (basicos dentro del 60 %). */
        fun make(
            recommendation: BudgetRecommender.Recommendation,
            fixedByCategory: Map<String, BigDecimal>,
            debtMinimums: BigDecimal,
            debtsWithoutMinimum: Int,
        ): BudgetBalancePlan? {
            val r = recommendation
            val income = r.income
            if (income.signum() <= 0) return null
            val basics = r.total(BudgetRecommender.Group.BASICS)
            val fixedOther = r.lines.filter { it.isFixed && it.group != BudgetRecommender.Group.BASICS }.map { it.amount }.sumDecimal()
            val gap = maxOf(basics + fixedOther - income, BigDecimal.ZERO)
            val basicsCap = BudgetRecommender.cap(BudgetRecommender.Group.BASICS, income)
            if (!(gap.signum() > 0 || basics > basicsCap)) return null

            val money: (BigDecimal) -> String = { MoneyFormat.appCurrency(it.roundedTo(0)) }
            val texts = mutableListOf<Triple<String, String, Action?>>()

            // 1. La foto real.
            if (debtsWithoutMinimum > 0) {
                texts.add(Triple("📝", L("Anota la cuota real de tus deudas (hoy la estimamos en 3% del saldo) y todos tus gastos del mes, también los pequeños: así ves a dónde se va el dinero."), Action.DEBTS))
            } else {
                texts.add(Triple("📝", L("Anota todos tus gastos del mes, también los pequeños (café, antojos, comisiones): así ves a dónde se va el dinero."), null))
            }
            // 2. Lo basico hasta el 60 %: el pago fijo que mas se pasa.
            val worst = BudgetRecommender.basicsShares
                .mapNotNull { (category, share) ->
                    val amount = fixedByCategory[category.raw] ?: return@mapNotNull null
                    if (amount <= income.multiply(share)) null else Triple(category, amount, income.multiply(share))
                }
                .maxByOrNull { it.second - it.third }
            if (worst != null) {
                val (category: TransactionCategory, amount, ideal) = worst
                texts.add(
                    Triple(
                        "🏠",
                        L(
                            "Lo básico debe quedar en máximo el 60%% (%@). %@ se lleva el %@ de tus ingresos y lo recomendado es hasta %@: busca bajarlo, y compara tarifas de internet, luz y seguros.",
                            money(basicsCap), category.displayName, BudgetRecommender.percentText(amount.dividedBy(income)), money(ideal),
                        ),
                        Action.FIXED_PAYMENTS,
                    )
                )
            } else {
                texts.add(Triple("🏠", L("Lo básico debe quedar en máximo el 60%% (%@): compara tarifas de internet, luz y seguros, y prueba un súper más barato.", money(basicsCap)), Action.FIXED_PAYMENTS))
            }
            // 3. Control.
            val fixedLuxuries = r.lines.filter { it.isFixed && it.group == BudgetRecommender.Group.LUXURIES }.map { it.amount }.sumDecimal()
            texts.add(
                Triple(
                    "⏸️",
                    if (fixedLuxuries.signum() > 0) {
                        L("Cancela las suscripciones que no uses (hoy pagas %@ al mes) y, antes de comprar algo, espera 24 horas y pregúntate si lo necesitas.", money(fixedLuxuries))
                    } else {
                        L("Antes de comprar algo, espera 24 horas y pregúntate si lo necesitas. Mientras te equilibras, deja en pausa comer fuera y las compras no necesarias.")
                    },
                    if (fixedLuxuries.signum() > 0) Action.FIXED_PAYMENTS else null,
                )
            )
            // 4. Fondo de emergencia.
            val monthlySpend = maxOf(basics, income.multiply(BudgetRecommender.perMilleValue(600)))
            texts.add(Triple("🛟", L("Arma un fondo de emergencia de al menos 3 meses de gastos (%@) con tu ahorro de los primeros meses, antes de abonar extra a las deudas.", money(monthlySpend * 3)), null))
            // 5. Deudas.
            if (debtMinimums.signum() > 0) {
                texts.add(Triple("💳", L("Paga siempre todas las cuotas. Ordena tus deudas de menor a mayor cuota (si alguna tiene un interés muy alto, esa primero) y, cuando acabes una, pasa esa cuota a la siguiente. No vuelvas a tomar deuda para consumo."), Action.DEBTS))
            }
            // 6. Ahorro automatico.
            val ten = income.multiply(BudgetRecommender.savingsShare).roundedTo(0)
            val five = income.multiply(BudgetRecommender.savingsFloorShare).roundedTo(0)
            texts.add(Triple("🐷", L("Programa en tu banco que el día de cobro pase el 10%% (%@) a tu cuenta de ahorro. Si hoy no alcanza, empieza con el 5%% (%@).", money(ten), money(five)), null))

            val steps = texts.mapIndexed { index, item -> Step(index + 1, item.first, item.second, item.third) }
            return BudgetBalancePlan(gap, steps)
        }
    }
}
