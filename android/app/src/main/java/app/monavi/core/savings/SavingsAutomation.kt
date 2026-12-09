package app.monavi.core.savings

import app.monavi.core.AppCountry
import app.monavi.core.dividedBy
import app.monavi.core.minOf
import app.monavi.data.model.SavingsGoal
import java.math.BigDecimal
import java.math.RoundingMode

// Port de MonAvi/Core/SavingsAutomation.swift (las cuentas y la eleccion de meta).

/** «Págate primero» y «Redondeo» (1.1.5): ahorro casi sin pensarlo. */
object SavingsAutomationMath {
    private val TEN_PERCENT: BigDecimal = BigDecimal.ONE.dividedBy(10)

    /** Ingresos chicos no se ofrecen (10% de $8 no motiva). */
    val minimumIncome: BigDecimal
        get() = if (AppCountry.current == AppCountry.COLOMBIA) BigDecimal(100_000) else BigDecimal(20)

    /** Unidad del redondeo: al dólar siguiente, o a los mil pesos. */
    val roundUpUnit: BigDecimal
        get() = if (AppCountry.current == AppCountry.COLOMBIA) BigDecimal(1_000) else BigDecimal.ONE

    /** Lo juntado del redondeo se aporta al llegar a esto. */
    val roundUpFlushAmount: BigDecimal
        get() = if (AppCountry.current == AppCountry.COLOMBIA) BigDecimal(20_000) else BigDecimal(5)

    /**
     * Cuánto apartar de un ingreso: el 10% (o `share`, nunca más del 10%),
     * redondeado hacia abajo a la unidad ($455 propone $45). null si no vale la pena.
     */
    fun payYourselfFirstAmount(income: BigDecimal, share: BigDecimal = TEN_PERCENT): BigDecimal? {
        val value = income.abs()
        if (value < minimumIncome || share.signum() <= 0) return null
        val unit = roundUpUnit
        val quotient = value.multiply(minOf(share, TEN_PERCENT)).dividedBy(unit)
        val amount = quotient.setScale(0, RoundingMode.FLOOR).multiply(unit)
        return if (amount.signum() > 0) amount else null
    }

    /** Lo que falta para redondear un gasto: $4.35 → $0.65; $5 → 0. */
    fun roundUpDifference(expense: BigDecimal): BigDecimal {
        val value = expense.abs()
        if (value.signum() <= 0) return BigDecimal.ZERO
        return EmergencyFundLadder.roundUp(value, roundUpUnit).subtract(value)
    }
}

object SavingsAutomation {
    const val PAY_YOURSELF_FIRST_KEY = "monavi.payYourselfFirst"
    const val ROUND_UP_KEY = "monavi.roundUp.enabled"
    const val ROUND_UP_GOAL_KEY = "monavi.roundUp.goalId"

    fun pendingKey(userId: String): String = "monavi.roundUp.pending.${userId.uppercase()}"

    /** A qué meta va el ahorro: el fondo de emergencia si lo hay; si no, la próxima meta sin cumplir. */
    fun suggestedGoal(goals: List<SavingsGoal>, userId: String): SavingsGoal? {
        val emergency = EmergencyFund.goal(goals, userId)
        if (emergency != null && !emergency.isAchieved) return emergency
        return goals.filter { !it.isAchieved }.minByOrNull { it.targetDateValue }
    }
}
