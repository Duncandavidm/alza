package app.monavi.core

import app.monavi.core.i18n.AppLanguage
import app.monavi.data.model.Debt
import app.monavi.data.model.SavingsGoal
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.roundToInt

/**
 * Port de MonAvi/Core/SurplusAdviceService.swift (la parte sin red).
 *
 * Cuando la persona termina de pagar todas sus cuentas pendientes y le queda
 * dinero, arma un consejo con sus propios datos: si tiene una deuda activa, esa
 * va primero (ningún ahorro rinde más que dejar de pagar intereses); si no, su
 * meta de ahorro más cercana; si no tiene ninguna, un consejo según el monto.
 *
 * @param debts activas, la de mayor interés primero.
 * @param goals la meta más cercana primero.
 */
object SurplusAdvice {
    fun build(surplus: BigDecimal, debts: List<Debt>, goals: List<SavingsGoal>): String? {
        if (surplus.signum() <= 0) return null
        val amountText = MoneyFormat.appCurrency(surplus)

        debts.firstOrNull()?.let { worstDebt ->
            val rateText = worstDebt.interestRateMonthly?.let { rate ->
                L(" (%@%%/mes de interes)", String.format(AppLanguage.current.formattingLocale, "%.1f", rate.toDouble()))
            } ?: ""
            // Si ya tiene algo apartado en alguna meta (posible colchón), se le plantea
            // como una decisión entre reforzar esa reserva y abonar a la deuda.
            val hasSomeReserve = goals.any { it.currentAmount.signum() > 0 }
            return if (hasSomeReserve) {
                L(
                    "Pagaste tus cuentas y te quedaron %@. Tienes deuda con %@%@ — abonarla rinde mas que cualquier ahorro, pero antes revisa si tu colchon actual te alcanza para imprevistos. Si si, destinalo a la deuda; si no, considera repartirlo entre tu reserva y la deuda.",
                    amountText, worstDebt.creditor, rateText,
                )
            } else {
                L(
                    "Pagaste tus cuentas y te quedaron %@. Antes de ahorrarlo o invertirlo, te conviene abonarlo a tu deuda con %@%@ — ningun ahorro te rinde mas que dejar de pagar esos intereses.",
                    amountText, worstDebt.creditor, rateText,
                )
            }
        }

        goals.firstOrNull { !it.isAchieved }?.let { goal ->
            if (surplus >= goal.remainingAmount) {
                return L(
                    "Pagaste tus cuentas y te quedaron %@ — eso alcanza para completar tu meta \"%@\" %@. ¿Lo aportamos?",
                    amountText, goal.name, goal.emoji,
                )
            }
            val newProgress = if (goal.targetAmount.signum() > 0) {
                minOf(1.0, (goal.currentAmount + surplus).divide(goal.targetAmount, MathContext.DECIMAL128).toDouble())
            } else {
                1.0
            }
            val pct = (newProgress * 100).roundToInt()
            return L(
                "Pagaste tus cuentas y te quedaron %@. Si lo aportas a tu meta \"%@\" %@, llegarias al %@%% — vas en %@%% ahorita.",
                amountText, goal.name, goal.emoji, "$pct", "${(goal.progress * 100).roundToInt()}",
            )
        }

        return when {
            surplus < BigDecimal(20) -> L(
                "Pagaste tus cuentas y te quedaron %@. Es poco para invertir, pero es perfecto para empezar tu fondo de emergencia — cada poquito cuenta.",
                amountText,
            )
            surplus < BigDecimal(100) -> L(
                "Pagaste tus cuentas y te quedaron %@. Buen momento para crear una meta de ahorro en MonAvi — hasta un fondo de emergencia chico te da colchon para el proximo imprevisto.",
                amountText,
            )
            surplus < BigDecimal(500) -> L(
                "Pagaste tus cuentas y te quedaron %@. Si ya tienes de 3 a 6 meses de gastos ahorrados, es buen monto para empezar a invertir; si no, te conviene completar ese fondo primero.",
                amountText,
            )
            else -> L(
                "Pagaste tus cuentas y te quedaron %@ — un sobrante grande. Antes de invertirlo, confirma que ya cubres de 3 a 6 meses de gastos en tu fondo de emergencia; si ya los tienes, este es buen momento para ponerlo a trabajar.",
                amountText,
            )
        }
    }
}
