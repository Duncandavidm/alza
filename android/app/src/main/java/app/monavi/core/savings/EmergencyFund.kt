package app.monavi.core.savings

import app.monavi.core.AppCountry
import app.monavi.core.Dec
import app.monavi.core.KeyValueStore
import app.monavi.core.L
import app.monavi.core.MonAviStores
import app.monavi.core.dividedBy
import app.monavi.core.foldedLowercase
import app.monavi.core.swiftDescription
import app.monavi.core.times
import app.monavi.data.model.SavingsGoal
import java.math.BigDecimal
import java.math.RoundingMode

// Port de MonAvi/Core/EmergencyFund.swift

/**
 * «Fondo de emergencia por escalones» (1.1.5): primero un colchón inicial
 * ($500), luego 1, 3 y 6 meses de gastos. Lógica pura.
 */
object EmergencyFundLadder {
    data class Step(
        /** 1 = el primero. */
        val number: Int,
        val amount: BigDecimal,
        val title: String,
    )

    const val EMOJI = "🛟"

    val goalName: String get() = L("Fondo de emergencia")

    /** El primer colchón: lo que cubre un imprevisto chico. */
    val starterAmount: BigDecimal
        get() = if (AppCountry.current == AppCountry.COLOMBIA) BigDecimal(2_000_000) else BigDecimal(500)

    /** Para que los montos queden redondos ($1,460 y no $1,453.27). */
    private val roundingUnit: BigDecimal
        get() = if (AppCountry.current == AppCountry.COLOMBIA) BigDecimal(50_000) else BigDecimal(10)

    /** Hacia arriba al multiplo de `unit` (NSDecimalRound .up = techo). */
    fun roundUp(value: BigDecimal, unit: BigDecimal): BigDecimal {
        if (unit.signum() <= 0) return value
        return value.dividedBy(unit).setScale(0, RoundingMode.CEILING).multiply(unit)
    }

    /** Los escalones según lo que gasta al mes; los que no superan al anterior se saltan. */
    fun steps(monthlySpending: BigDecimal): List<Step> {
        val raw = mutableListOf(starterAmount to L("Primer colchón"))
        if (monthlySpending.signum() > 0) {
            for ((months, title) in listOf(1 to L("1 mes de gastos"), 3 to L("3 meses de gastos"), 6 to L("6 meses de gastos"))) {
                val amount = roundUp(monthlySpending * months, roundingUnit)
                if (amount > (raw.lastOrNull()?.first ?: BigDecimal.ZERO)) raw.add(amount to title)
            }
        }
        return raw.mapIndexed { index, (amount, title) -> Step(index + 1, amount, title) }
    }

    /** El escalón en el que va (el primero que todavía no alcanza). null si ya completó todos. */
    fun currentStep(saved: BigDecimal, steps: List<Step>): Step? = steps.firstOrNull { saved < it.amount }

    fun completedCount(saved: BigDecimal, steps: List<Step>): Int = steps.count { saved >= it.amount }
}

/** La parte local (sin red) de `EmergencyFund`: reconocer la meta y su escalón. */
object EmergencyFund {
    private fun goalIdKey(userId: String) = "monavi.emergencyGoalId.${userId.uppercase()}"
    private fun createdKey(userId: String) = "monavi.emergencyGoalCreated.${userId.uppercase()}"
    private fun spendingKey(userId: String) = "monavi.emergencyMonthlySpending.${userId.uppercase()}"

    /** Cuenta reiniciada: la meta vieja ya no existe y se puede volver a crear. */
    fun clearLocal(userId: String, store: KeyValueStore = MonAviStores.standard) {
        for (key in listOf(goalIdKey(userId), createdKey(userId), spendingKey(userId))) store.remove(key)
    }

    fun monthlySpending(userId: String, store: KeyValueStore = MonAviStores.standard): BigDecimal =
        Dec.parse(store.getString(spendingKey(userId))) ?: BigDecimal.ZERO

    fun saveMonthlySpending(value: BigDecimal, userId: String, store: KeyValueStore = MonAviStores.standard) {
        if (value.signum() > 0) store.putString(spendingKey(userId), value.swiftDescription())
    }

    fun steps(userId: String, store: KeyValueStore = MonAviStores.standard): List<EmergencyFundLadder.Step> =
        EmergencyFundLadder.steps(monthlySpending(userId, store))

    /** Lo creado una vez no se vuelve a crear (si la borró, no la quiere). */
    fun wasCreated(userId: String, store: KeyValueStore = MonAviStores.standard): Boolean =
        store.getBoolean(createdKey(userId)) ?: false

    fun markCreated(goalId: String, userId: String, store: KeyValueStore = MonAviStores.standard) {
        store.putString(goalIdKey(userId), goalId.uppercase())
        store.putBoolean(createdKey(userId), true)
    }

    /** La meta del fondo: la que creó MonAvi o una que la persona llamó así. */
    fun goal(goals: List<SavingsGoal>, userId: String, store: KeyValueStore = MonAviStores.standard): SavingsGoal? {
        store.getString(goalIdKey(userId))?.let { raw ->
            goals.firstOrNull { it.id.equals(raw, ignoreCase = true) }?.let { return it }
        }
        return goals.firstOrNull { goal ->
            val name = goal.name.foldedLowercase()
            name.contains("emergencia") || name.contains("emergency")
        }
    }

    fun isEmergencyGoal(goal: SavingsGoal, userId: String, store: KeyValueStore = MonAviStores.standard): Boolean =
        goal(listOf(goal), userId, store) != null

    /** «Escalón 2 de 4 · 1 mes de gastos». */
    fun caption(goal: SavingsGoal, userId: String, store: KeyValueStore = MonAviStores.standard): String? {
        if (!isEmergencyGoal(goal, userId, store)) return null
        val steps = steps(userId, store)
        val step = EmergencyFundLadder.currentStep(goal.currentAmount, steps) ?: return L("Fondo de emergencia completo 🎉")
        return L("Escalón %@ de %@ · %@", "${step.number}", "${steps.size}", step.title)
    }

    /**
     * El escalón al que hay que subir la meta: ya llegó al monto y el
     * siguiente escalón es mayor que su objetivo. null si no toca subir.
     */
    fun stepToRaise(goal: SavingsGoal, steps: List<EmergencyFundLadder.Step>): EmergencyFundLadder.Step? {
        if (goal.currentAmount < goal.targetAmount) return null
        val next = EmergencyFundLadder.currentStep(goal.currentAmount, steps) ?: return null
        return if (next.amount > goal.targetAmount) next else null
    }
}
