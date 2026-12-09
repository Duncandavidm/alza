package app.monavi.core

import app.monavi.core.FinancialSnapshot.DebtInput
import app.monavi.core.FinancialSnapshot.DebtLevel
import app.monavi.core.FinancialSnapshot.Health
import app.monavi.core.insights.FinancialHealthInputs
import app.monavi.core.notifications.NotificationManager
import app.monavi.core.onboarding.OnboardingForm
import app.monavi.core.onboarding.PayFrequency
import app.monavi.core.recurring.RecurringDetector
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MonAviJson
import app.monavi.data.model.MovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * 1.0.4: "Tu foto financiera" (fin del onboarding y Análisis), montos
 * escritos a mano y deteccion de gastos que se repiten cada mes.
 */
class FinancialSnapshotTests {
    private val calendar = MonAviCalendar(PANAMA, firstWeekday = 1)

    private fun date(year: Int, month: Int, day: Int): Instant = calendar.date(year, month, day, 12)

    @Before
    fun setUp() = resetCountry()

    // MARK: - Foto financiera

    @Test
    fun testHealthyProfileIsGood() {
        val snapshot = FinancialSnapshot(monthlyIncome = 2000, fixedExpenses = 700, debts = emptyList(), cash = 1500, savings = 1000)
        assertDec(1300, snapshot.freeMoney)
        assertEquals(0.35, snapshot.fixedShare ?: 0.0, 0.001)
        // Sin un mes de movimientos reales no pasa de «En camino» (1.1.5).
        assertEquals(Health.ON_TRACK, snapshot.health)
        assertEquals("📝", snapshot.nextStep.emoji)
        assertFalse(snapshot.plan.isEmpty())
        assertTrue(snapshot.plan.size <= 3)
    }

    @Test
    fun testCreditUtilizationAndPlan() {
        val card = DebtInput(name = "Tarjeta", balance = d(1600), creditLimit = d(2000), minimumPayment = d(80))
        val snapshot = FinancialSnapshot(monthlyIncome = 1500, fixedExpenses = 650, debts = listOf(card), cash = 300, savings = 0)
        assertEquals(0.8, snapshot.creditUtilization ?: 0.0, 0.001)
        assertEquals(Health.AT_RISK, snapshot.health)
        assertTrue(snapshot.plan.any { it.text.contains("Baja Tarjeta a menos de $600") })
        assertTrue(snapshot.observations.any { it.text.contains("usas el 80%") })
    }

    @Test
    fun testOverdueDebtComesFirstInPlan() {
        val loan = DebtInput(name = "Préstamo", balance = d(900), minimumPayment = d(120), isOverdue = true)
        val snapshot = FinancialSnapshot(monthlyIncome = 1200, fixedExpenses = 400, debts = listOf(loan), cash = 100, savings = 0)
        assertEquals(Health.AT_RISK, snapshot.health)
        assertTrue(snapshot.plan.firstOrNull()?.text?.contains("Ponte al día con Préstamo") ?: false)
    }

    @Test
    fun testMissingMinimumIsEstimatedAtThreePercent() {
        val card = DebtInput(name = "Visa", balance = d(1000))
        assertDec(30, FinancialSnapshot.minimum(card))
    }

    @Test
    fun testCommitmentsAboveIncome() {
        val snapshot = FinancialSnapshot(monthlyIncome = 800, fixedExpenses = 950, debts = emptyList(), cash = 0, savings = 0)
        assertDec(-150, snapshot.freeMoney)
        assertEquals(Health.AT_RISK, snapshot.health)
        assertTrue(snapshot.plan.any { it.text.contains("Recorta $150") })
    }

    @Test
    fun testNoIncomeStillGivesObservations() {
        val snapshot = FinancialSnapshot(monthlyIncome = 0, fixedExpenses = 300, debts = emptyList(), cash = 0, savings = 0)
        assertNull(snapshot.fixedShare)
        assertTrue(snapshot.observations.any { it.text.contains("No anotaste un ingreso fijo") })
    }

    @Test
    fun testMoneyFormat() {
        assertEquals("$1,600", FinancialSnapshot.money(1600))
        assertEquals("$52.30", FinancialSnapshot.money(d("52.3")))
    }

    @Test
    fun testOnboardingMonthlyIncomeByFrequency() {
        val viewModel = OnboardingForm()
        viewModel.hasFixedIncome = true
        viewModel.fixedIncomeAmountText = "500"
        viewModel.fixedIncomeFrequency = PayFrequency.BIWEEKLY
        viewModel.fixedIncomeDay = 15
        viewModel.fixedIncomeSecondDay = 30
        assertDec(1000, viewModel.monthlyFixedIncome)
        viewModel.fixedIncomeFrequency = PayFrequency.MONTHLY
        assertDec(500, viewModel.monthlyFixedIncome)
        viewModel.commonBills[0].isEnabled = true
        viewModel.commonBills[0].amountText = "50"
        assertDec(50, viewModel.monthlyFixedExpenses)
    }

    // MARK: - Montos escritos

    @Test
    fun testAmountParser() {
        assertDec(d("52.30"), RecurringAmountParser.parse("52,30"))
        assertDec(d("52.30"), RecurringAmountParser.parse("$52.30"))
        assertDec(d("1250.50"), RecurringAmountParser.parse(" 1,250.50 "))
        assertDec(d("1250.50"), RecurringAmountParser.parse("1.250,50"))
        assertDec(1250, RecurringAmountParser.parse("1,250"))
        assertDec(48, RecurringAmountParser.parse("48"))
        assertNull(RecurringAmountParser.parse("cincuenta"))
        assertNull(RecurringAmountParser.parse("0"))
        assertNull(RecurringAmountParser.parse(""))
    }

    // MARK: - Gastos que se repiten

    private val account = UUID.randomUUID().toString()

    private fun entry(text: String, amount: Int, `when`: Instant): RecurringDetector.Entry =
        RecurringDetector.Entry(description = text, amount = d(amount), date = `when`, accountId = account, category = "housing")

    @Test
    fun testDetectsSameExpenseTwoMonthsInARow() {
        val entries = listOf(entry("Luz", 48, date(2026, 10, 12)), entry("luz ", 55, date(2026, 11, 13)))
        val result = RecurringDetector.suggestions(entries, existingNames = emptyList(), dismissed = emptySet(), now = date(2026, 11, 21), calendar = calendar)
        assertEquals(1, result.size)
        assertDec(55, result.firstOrNull()?.amount)
        assertEquals("Luz", result.firstOrNull()?.name)
        assertEquals(13, result.firstOrNull()?.dayOfMonth)
        assertEquals("octubre y noviembre", result.firstOrNull()?.monthsText)
        assertEquals("el 12 de octubre y el 13 de noviembre", result.firstOrNull()?.datesText)
        assertEquals(true, result.firstOrNull()?.paidThisMonth)
        // Se pregunta el mismo dia del mes siguiente: 13 de diciembre.
        val due = result.firstOrNull()?.nextDueDate(calendar = calendar)
        assertEquals(12, due?.let { calendar.month(it) })
        assertEquals(13, due?.let { calendar.day(it) })
    }

    @Test
    fun testNotPaidThisMonthAsksThisMonth() {
        val entries = listOf(entry("Internet", 35, date(2026, 9, 5)), entry("Internet", 35, date(2026, 10, 5)))
        val result = RecurringDetector.suggestions(entries, existingNames = emptyList(), dismissed = emptySet(), now = date(2026, 11, 21), calendar = calendar)
        assertEquals(false, result.firstOrNull()?.paidThisMonth)
        val due = result.firstOrNull()?.nextDueDate(calendar = calendar)
        assertEquals(11, due?.let { calendar.month(it) })
        assertEquals(5, due?.let { calendar.day(it) })
    }

    @Test
    fun testDueDayClampsToShortMonths() {
        val entries = listOf(entry("Colegio", 120, date(2026, 12, 31)), entry("Colegio", 120, date(2027, 1, 31)))
        val result = RecurringDetector.suggestions(entries, existingNames = emptyList(), dismissed = emptySet(), now = date(2027, 1, 31), calendar = calendar)
        val due = result.firstOrNull()?.nextDueDate(calendar = calendar)
        assertEquals(28, due?.let { calendar.day(it) })
    }

    @Test
    fun testSuggestedReminderWhenDayAlreadyPassed() {
        val now = calendar.date(2026, 11, 21, 15)
        val past = date(2026, 11, 5)
        val reminder = NotificationManager.suggestedReminderDate(due = past, now = now, calendar = calendar)
        assertEquals(22, calendar.day(reminder))
        assertEquals(9, calendar.hour(reminder))
        val future = date(2026, 12, 13)
        assertEquals(future, NotificationManager.suggestedReminderDate(due = future, now = now, calendar = calendar))
    }

    @Test
    fun testIgnoresFrequentPurchasesExistingAndDismissed() {
        val now = date(2026, 11, 21)
        val groceries = listOf(entry("Super", 40, date(2026, 10, 3)), entry("Super", 35, date(2026, 10, 20)), entry("Super", 42, date(2026, 11, 5)))
        assertTrue(RecurringDetector.suggestions(groceries, existingNames = emptyList(), dismissed = emptySet(), now = now, calendar = calendar).isEmpty())

        val netflix = listOf(entry("Netflix", 15, date(2026, 10, 8)), entry("Netflix", 15, date(2026, 11, 8)))
        assertTrue(RecurringDetector.suggestions(netflix, existingNames = listOf("Netflix"), dismissed = emptySet(), now = now, calendar = calendar).isEmpty())
        assertTrue(RecurringDetector.suggestions(netflix, existingNames = emptyList(), dismissed = setOf("netflix"), now = now, calendar = calendar).isEmpty())
    }

    @Test
    fun testIgnoresNonConsecutiveOrVeryDifferentAmounts() {
        val now = date(2026, 11, 21)
        val gap = listOf(entry("Gimnasio", 30, date(2026, 9, 2)), entry("Gimnasio", 30, date(2026, 11, 2)))
        assertTrue(RecurringDetector.suggestions(gap, existingNames = emptyList(), dismissed = emptySet(), now = now, calendar = calendar).isEmpty())

        val different = listOf(entry("Regalo", 20, date(2026, 10, 2)), entry("Regalo", 90, date(2026, 11, 2)))
        assertTrue(RecurringDetector.suggestions(different, existingNames = emptyList(), dismissed = emptySet(), now = now, calendar = calendar).isEmpty())
    }

    // MARK: - Sobreendeudamiento y estudio real

    @Test
    fun testOverIndebtedWhenPaymentsTakeTooMuchIncome() {
        val card = DebtInput(name = "Visa", balance = d(3000), creditLimit = d(5000), minimumPayment = d(300))
        val loan = DebtInput(name = "Préstamo", balance = d(4000), minimumPayment = d(250))
        val snapshot = FinancialSnapshot(monthlyIncome = 1200, fixedExpenses = 300, debts = listOf(card, loan), cash = 100, savings = 0)
        assertEquals(550.0 / 1200.0, snapshot.paymentShare ?: 0.0, 0.001)
        assertEquals(DebtLevel.HIGH, snapshot.debtLevel)
        val alert = snapshot.debtAlert
        assertEquals("Te estás sobreendeudando", alert?.title)
        assertTrue(alert?.message?.contains("Debes $7,000, el 583% de lo que ganas en un mes") ?: false)
        assertTrue(alert?.message?.contains("46% de tus ingresos") ?: false)
        // Para quedar en 36%: 550 / 0.36 = 1528 -> faltan $328 al mes.
        assertDec(328, snapshot.incomeNeededIncrease)
        assertTrue(snapshot.plan.any { it.text.contains("aumenta tus ingresos en unos $328") })
    }

    @Test
    fun testHealthyDebtHasNoAlert() {
        val card = DebtInput(name = "Visa", balance = d(200), creditLimit = d(2000), minimumPayment = d(25))
        val snapshot = FinancialSnapshot(monthlyIncome = 2500, fixedExpenses = 800, debts = listOf(card), cash = 2000, savings = 1000)
        assertEquals(DebtLevel.HEALTHY, snapshot.debtLevel)
        assertNull(snapshot.debtAlert)
    }

    @Test
    fun testRealDataOverridesDeclaredIncomeAndDetectsOverspending() {
        val snapshot = FinancialSnapshot(
            monthlyIncome = 1500, fixedExpenses = 400, debts = emptyList(), cash = 50, savings = 0,
            realIncome = 1100, realSpending = 1300, realMonths = 2,
        )
        assertTrue(snapshot.usesRealData)
        assertDec(1100, snapshot.income)
        assertDec(200, snapshot.overspending)
        assertEquals("Estás gastando más de lo que ganas", snapshot.debtAlert?.title)
        assertEquals(Health.AT_RISK, snapshot.health)
        assertTrue(snapshot.observations.any { it.text.contains("Es menos que el ingreso fijo que nos dijiste") })
    }

    private fun transaction(type: MovementType, amount: Int, daysAgo: Double, now: Instant): FinanceTransaction {
        // ISO8601DateFormatter: a segundos enteros.
        val occurred = Instant.ofEpochSecond(now.minusMillis((daysAgo * 86_400_000).toLong()).epochSecond)
        val json = """
        {"id":"${UUID.randomUUID()}","user_id":"${UUID.randomUUID()}","account_id":"${UUID.randomUUID()}",
         "amount":${BigDecimal(amount).toPlainString()},"movement_type":"${type.raw}","tags":[],
         "occurred_at":"$occurred",
         "created_at":"${Instant.ofEpochSecond(now.epochSecond)}"}
        """
        return MonAviJson.decodeFromString(FinanceTransaction.serializer(), json)
    }

    @Test
    fun testRealAveragesNeedAMonthAndIgnoreTransfers() {
        val now = date(2026, 11, 21)
        val rows = listOf(
            transaction(MovementType.INGRESO, 1000, daysAgo = 10.0, now = now),
            transaction(MovementType.INGRESO, 1000, daysAgo = 40.0, now = now),
            transaction(MovementType.GASTO, -700, daysAgo = 5.0, now = now),
            transaction(MovementType.GASTO, -500, daysAgo = 45.0, now = now),
            transaction(MovementType.TRANSFERENCIA, -300, daysAgo = 3.0, now = now),
        )
        // Solo 2 semanas de historial: todavia no hay promedio real.
        assertNull(FinancialHealthInputs.realAverages(transactions = rows, historyStart = now.minusSeconds(14L * 86_400), now = now))
        // 2 meses de historial: promedio de 2 meses, sin contar la transferencia.
        val real = FinancialHealthInputs.realAverages(transactions = rows, historyStart = now.minusSeconds(60L * 86_400), now = now)
        assertEquals(2, real?.months)
        assertDec(1000, real?.income)
        assertDec(600, real?.spending)
    }

    // MARK: - Tarjeta de credito

    private fun debt(balance: Int, limit: Int?, minimum: Int? = null, name: String = "Visa", day: Int? = 15): Debt = Debt(
        id = UUID.randomUUID().toString(), userId = UUID.randomUUID().toString(), creditor = name, balance = d(balance),
        creditLimit = limit?.let { d(it) }, interestRateMonthly = null, minimumPayment = minimum?.let { d(it) }, dueDate = null,
        isOverdue = false, status = DebtStatus.ACTIVE, createdAt = Instant.now(), updatedAt = Instant.now(), paymentDay = day,
    )

    @Test
    fun testCardHelpers() {
        val card = debt(balance = 1600, limit = 2000)
        assertTrue(card.isCard)
        assertDec(400, card.availableCredit)
        assertDec(48, card.estimatedMinimum)
        assertDec(80, debt(balance = 1600, limit = null, minimum = 80).estimatedMinimum)
        assertFalse(debt(balance = 900, limit = null, name = "Préstamo carro").isCard)
        assertTrue(debt(balance = 900, limit = null, name = "Tarjeta de Crédito").isCard)
    }

    @Test
    fun testNextPaymentDate() {
        val now = date(2026, 11, 21)
        val later = CreditCardSchedule.nextDueDate(paymentDay = 25, now = now, calendar = calendar)
        assertEquals(25, later?.let { calendar.day(it) })
        assertEquals(11, later?.let { calendar.month(it) })
        val passed = CreditCardSchedule.nextDueDate(paymentDay = 15, now = now, calendar = calendar)
        assertEquals(12, passed?.let { calendar.month(it) })
        val february = CreditCardSchedule.nextDueDate(paymentDay = 31, now = date(2027, 2, 3), calendar = calendar)
        assertEquals(28, february?.let { calendar.day(it) })
        assertEquals(4, CreditCardSchedule.daysUntil(later!!, now = now, calendar = calendar))
    }

    // MARK: - Tu salud financiera: 4 niveles (1.1.5)

    @Test
    fun testHealthyWithRealData() {
        val snapshot = FinancialSnapshot(
            monthlyIncome = 2000, fixedExpenses = 700, debts = emptyList(), cash = 1000, savings = 4000,
            realIncome = 2000, realSpending = 1600, realMonths = 3,
        )
        assertEquals(0.2, snapshot.savingsRate ?: 0.0, 0.001)
        assertEquals(Health.HEALTHY, snapshot.health)
        assertNull(snapshot.health.next)
        assertEquals("🌱", snapshot.nextStep.emoji)
        assertTrue(snapshot.indicators.all { it.level == Health.HEALTHY })
    }

    @Test
    fun testNoCushionNeedsWork() {
        val snapshot = FinancialSnapshot(
            monthlyIncome = 1500, fixedExpenses = 600, debts = emptyList(), cash = 800, savings = 0,
            realIncome = 1500, realSpending = 1450, realMonths = 2,
        )
        assertEquals(Health.NEEDS_WORK, snapshot.health)
        assertEquals(Health.ON_TRACK, snapshot.health.next)
        assertTrue(snapshot.nextStep.text, snapshot.nextStep.text.contains("Te faltan $650"))
    }

    @Test
    fun testShortFundIsOnTrack() {
        val snapshot = FinancialSnapshot(
            monthlyIncome = 2000, fixedExpenses = 700, debts = emptyList(), cash = 500, savings = 2500,
            realIncome = 2000, realSpending = 1700, realMonths = 3,
        )
        assertEquals(Health.ON_TRACK, snapshot.health)
        assertTrue(snapshot.nextStep.text, snapshot.nextStep.text.contains("$5,100"))
        assertTrue(snapshot.nextStep.text, snapshot.nextStep.text.contains("Te faltan $2,100"))
    }

    @Test
    fun testOverspendingIsAtRiskAndSaysHowMuch() {
        val snapshot = FinancialSnapshot(
            monthlyIncome = 1200, fixedExpenses = 500, debts = emptyList(), cash = 3000, savings = 3000,
            realIncome = 1200, realSpending = 1350, realMonths = 2,
        )
        assertEquals(Health.AT_RISK, snapshot.health)
        assertTrue(snapshot.nextStep.text, snapshot.nextStep.text.contains("$150"))
        assertEquals(Health.AT_RISK, snapshot.indicators.firstOrNull { it.id == "savings" }?.level)
    }

    @Test
    fun testCardAboveThirtyPercentNeedsWork() {
        val card = DebtInput(name = "Visa", balance = d(500), creditLimit = d(1000), minimumPayment = d(25))
        val snapshot = FinancialSnapshot(
            monthlyIncome = 2500, fixedExpenses = 700, debts = listOf(card), cash = 2000, savings = 6000,
            realIncome = 2500, realSpending = 2000, realMonths = 3,
        )
        assertEquals(Health.NEEDS_WORK, snapshot.health)
        assertTrue(snapshot.nextStep.text, snapshot.nextStep.text.contains("Baja Visa a menos de $300"))
    }

    @Test
    fun testWithoutIncomeThereIsNoLevel() {
        val snapshot = FinancialSnapshot(monthlyIncome = 0, fixedExpenses = 300, debts = emptyList(), cash = 0, savings = 0)
        assertFalse(snapshot.hasEnoughData)
    }

    @Test
    fun testLevelsAreOrdered() {
        assertEquals(listOf(Health.AT_RISK, Health.NEEDS_WORK, Health.ON_TRACK, Health.HEALTHY), Health.entries.toList())
        assertTrue(Health.AT_RISK < Health.HEALTHY)
        assertEquals(Health.ON_TRACK, Health.NEEDS_WORK.next)
    }
}
