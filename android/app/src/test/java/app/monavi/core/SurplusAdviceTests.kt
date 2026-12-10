package app.monavi.core

import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.SavingsGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/** SurplusAdviceService de iOS: deuda > meta de ahorro > consejo según el monto. */
class SurplusAdviceTests {
    private fun debt(creditor: String, rate: String? = null) = Debt(
        id = UUID.randomUUID().toString(), userId = "u", creditor = creditor, balance = BigDecimal(800),
        creditLimit = null, interestRateMonthly = rate?.let { BigDecimal(it) }, minimumPayment = null, dueDate = null,
        isOverdue = false, status = DebtStatus.ACTIVE, createdAt = Instant.now(), updatedAt = Instant.now(), paymentDay = null,
    )

    private fun goal(target: Int, current: Int, name: String = "Viaje") = SavingsGoal(
        id = UUID.randomUUID().toString(), userId = "u", name = name, emoji = "✈️",
        targetAmount = BigDecimal(target), targetDate = "2099-01-01", currentAmount = BigDecimal(current),
        accountId = null, createdAt = Instant.now(), updatedAt = Instant.now(),
    )

    @Test fun nothingLeftNoAdvice() {
        assertNull(SurplusAdvice.build(BigDecimal.ZERO, emptyList(), emptyList()))
        assertNull(SurplusAdvice.build(BigDecimal(-50), listOf(debt("Banco")), emptyList()))
    }

    @Test fun debtComesFirstWithItsRate() {
        val text = SurplusAdvice.build(BigDecimal(150), listOf(debt("Tarjeta azul", "2.5")), listOf(goal(1000, 0)))!!
        assertTrue(text, text.contains("abonarlo a tu deuda con Tarjeta azul (2.5%/mes de interes)"))
        assertTrue(text, text.contains("$150.00"))
    }

    @Test fun debtWithSomeReserveIsADecision() {
        val text = SurplusAdvice.build(BigDecimal(150), listOf(debt("Banco")), listOf(goal(1000, 200)))!!
        assertTrue(text, text.contains("revisa si tu colchon actual te alcanza"))
        assertTrue(text, text.contains("deuda con Banco —"))
    }

    @Test fun goalThatCanBeCompleted() {
        val text = SurplusAdvice.build(BigDecimal(300), emptyList(), listOf(goal(1000, 800)))!!
        assertTrue(text, text.contains("alcanza para completar tu meta \"Viaje\" ✈️"))
    }

    @Test fun goalProgressWithTheSurplus() {
        val text = SurplusAdvice.build(BigDecimal(100), emptyList(), listOf(goal(1000, 400)))!!
        assertTrue(text, text.contains("llegarias al 50% — vas en 40% ahorita."))
    }

    @Test fun achievedGoalsAreSkipped() {
        val text = SurplusAdvice.build(BigDecimal(10), emptyList(), listOf(goal(100, 100)))!!
        assertTrue(text, text.contains("empezar tu fondo de emergencia"))
    }

    @Test fun adviceByAmount() {
        fun advice(amount: Int) = SurplusAdvice.build(BigDecimal(amount), emptyList(), emptyList())!!
        assertTrue(advice(19).contains("Es poco para invertir"))
        assertTrue(advice(20).contains("crear una meta de ahorro"))
        assertTrue(advice(100).contains("de 3 a 6 meses de gastos ahorrados"))
        assertEquals(true, advice(500).contains("un sobrante grande"))
    }
}
