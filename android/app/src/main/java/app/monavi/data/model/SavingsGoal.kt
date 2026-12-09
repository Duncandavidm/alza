package app.monavi.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.MathContext
import java.time.Instant
import java.time.Period
import java.time.ZoneId

// Port de MonAvi/Core/Models/SavingsGoal.swift

/** La columna `date` se maneja como String "yyyy-MM-dd" (en UTC), igual que iOS. */
object SavingsGoalDateFormat {
    fun string(date: Instant): String = InvoiceDateFormat.string(date)

    /** Si el texto no se entiende, "ahora" (igual que iOS). */
    fun date(string: String): Instant = InvoiceDateFormat.date(string) ?: Instant.now()
}

/**
 * Meta de ahorro. La cuota mensual NO se guarda: se recalcula siempre de
 * `targetAmount`, `currentAmount` y `targetDate`.
 */
@Serializable
data class SavingsGoal(
    val id: String,
    @SerialName("user_id") val userId: String,
    val name: String,
    val emoji: String,
    @SerialName("target_amount") val targetAmount: Money,
    @SerialName("target_date") val targetDate: String,
    @SerialName("current_amount") val currentAmount: Money,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("created_at") val createdAt: Timestamp,
    @SerialName("updated_at") val updatedAt: Timestamp,
) {
    val targetDateValue: Instant get() = SavingsGoalDateFormat.date(targetDate)

    val remainingAmount: BigDecimal get() = BigDecimal.ZERO.max(targetAmount - currentAmount)

    val progress: Double
        get() {
            if (targetAmount.signum() <= 0) return 0.0
            return minOf(1.0, currentAmount.divide(targetAmount, MathContext.DECIMAL128).toDouble())
        }

    val isAchieved: Boolean get() = currentAmount >= targetAmount

    fun isPastDue(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Boolean =
        !isAchieved && targetDateValue.localDay(zone) < now.localDay(zone)

    /**
     * Meses hasta la fecha limite, redondeando CUALQUIER fraccion hacia
     * arriba ("2 meses y 10 dias" cuenta como 3), y nunca menos de 1.
     */
    fun monthsRemaining(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Int {
        val start = now.localDay(zone)
        val end = targetDateValue.localDay(zone)
        if (!end.isAfter(start)) return 1
        val period = Period.between(start, end)
        val months = period.toTotalMonths().toInt()
        val extraDay = if (period.days > 0) 1 else 0
        return maxOf(1, months + extraDay)
    }

    /** Cuanto hay que aportar cada mes para llegar a la meta a tiempo. */
    fun monthlyContributionNeeded(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): BigDecimal {
        if (isAchieved) return BigDecimal.ZERO
        return remainingAmount.divide(BigDecimal(monthsRemaining(now, zone)), MathContext.DECIMAL128)
    }
}

@Serializable
data class NewSavingsGoal(
    @SerialName("user_id") val userId: String,
    val name: String,
    val emoji: String,
    @SerialName("target_amount") val targetAmount: Money,
    @SerialName("target_date") val targetDate: String,
    @SerialName("account_id") val accountId: String?,
)

/** Un aporte (+) o retiro (-) a una meta: historial inmutable (la fecha la pone el servidor). */
@Serializable
data class SavingsContribution(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("goal_id") val goalId: String,
    val amount: Money,
    @SerialName("created_at") val createdAt: Timestamp,
)

@Serializable
data class NewSavingsContribution(
    @SerialName("user_id") val userId: String,
    @SerialName("goal_id") val goalId: String,
    val amount: Money,
)
