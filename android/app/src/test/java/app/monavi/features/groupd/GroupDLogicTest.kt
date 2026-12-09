package app.monavi.features.groupd

import app.monavi.core.AppCountry
import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.MonAviCalendar
import app.monavi.core.MonAviStores
import app.monavi.core.debts.DebtPayoffPlanner
import app.monavi.core.levels.HabitEngine
import app.monavi.core.savings.EmergencyFund
import app.monavi.core.savings.SavingsAutomation
import app.monavi.core.savings.SavingsChallenge
import app.monavi.core.savings.SavingsChallengeState
import app.monavi.data.model.AIInsight
import app.monavi.data.model.AIQuotaEntry
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.AskFinancesResponse
import app.monavi.data.model.Budget
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.InsightKind
import app.monavi.data.model.NewDebt
import app.monavi.data.model.NewSavingsGoal
import app.monavi.data.model.SavingsContribution
import app.monavi.data.model.SavingsGoal
import app.monavi.data.model.SavingsGoalDateFormat
import app.monavi.features.debts.CreditCardFieldsDraft
import app.monavi.features.debts.DebtFreedomText
import app.monavi.features.debts.DebtsBackend
import app.monavi.features.debts.DebtsViewModel
import app.monavi.features.debts.QuickDebtPaymentLogic
import app.monavi.features.groupd.GroupDFixtures.USER
import app.monavi.features.groupd.GroupDFixtures.account
import app.monavi.features.groupd.GroupDFixtures.debt
import app.monavi.features.groupd.GroupDFixtures.expense
import app.monavi.features.groupd.GroupDFixtures.goal
import app.monavi.features.insights.AIConsentCenter
import app.monavi.features.insights.CelebrationCenter
import app.monavi.features.insights.InsightsBackend
import app.monavi.features.insights.InsightsViewModel
import app.monavi.features.insights.SpendingInsightsMath
import app.monavi.features.insights.SpendingInsightsViewModel
import app.monavi.features.insights.SpendingPeriod
import app.monavi.features.insights.VoiceQuestionAnswerer
import app.monavi.features.levels.LevelsBackend
import app.monavi.features.levels.LevelsViewModel
import app.monavi.features.levels.maturesText
import app.monavi.features.savings.SavingsChallengesLogic
import app.monavi.features.savings.SavingsGoalDraft
import app.monavi.features.savings.SavingsGoalsBackend
import app.monavi.features.savings.SavingsGoalsViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class GroupDLogicTest {
    private val panama = MonAviCalendar(ZoneId.of("America/Panama"))

    @Before
    fun setUp() {
        MonAviStores.standard = InMemoryKeyValueStore()
        MonAviStores.shared = InMemoryKeyValueStore()
        AppCountry.current = AppCountry.PANAMA
        CelebrationCenter.dismiss()
        AIConsentCenter.resetForTests()
    }

    private fun assertDec(expected: String, actual: BigDecimal?) {
        assertTrue("esperado $expected, llegó $actual", actual != null && actual.compareTo(BigDecimal(expected)) == 0)
    }

    // ---------------- Deudas ----------------

    private class FakeDebts(var debts: List<Debt>) : DebtsBackend {
        var paid: Pair<String, BigDecimal>? = null
        var failDelete = false
        override suspend fun fetchDebts(userId: String) = debts
        override suspend fun setCreditLimit(debtId: String, limit: BigDecimal) {}
        override suspend fun setPaymentDay(debtId: String, day: Int) {}
        override suspend fun update(
            debt: Debt, creditor: String, balance: BigDecimal, creditLimit: BigDecimal?, interestRateMonthly: BigDecimal?,
            minimumPayment: BigDecimal?, paymentDay: Int?, statementDay: Int?, dueDate: String?, isOverdue: Boolean,
        ) = debt.copy(creditor = creditor, balance = balance)
        override suspend fun add(new: NewDebt) = debt("new", new.creditor, new.balance.toPlainString())
        override suspend fun delete(debtId: String) {
            if (failDelete) error("sin red")
        }
        override suspend fun fetchAccounts(userId: String) = GroupDFixtures.accounts
        override suspend fun payDebt(debt: Debt, amount: BigDecimal, accountId: String, userId: String): Boolean {
            paid = debt.id to amount
            return amount >= debt.balance
        }
    }

    @Test fun debtsTotalCountsOnlyActive() = runTest {
        val vm = DebtsViewModel(FakeDebts(GroupDFixtures.debts + debt("d9", "Vieja", "500", status = DebtStatus.PAID_OFF)))
        vm.refresh(USER)
        assertDec("6930.50", vm.totalActiveBalance)
    }

    @Test fun debtsLimitAndPaymentDayUpdateLocally() = runTest {
        val vm = DebtsViewModel(FakeDebts(GroupDFixtures.debts))
        vm.refresh(USER)
        vm.setCreditLimit(BigDecimal(5000), vm.debts[1])
        vm.setPaymentDay(20, vm.debts[1])
        assertDec("5000", vm.debts[1].creditLimit)
        assertEquals(20, vm.debts[1].paymentDay)
    }

    @Test fun debtsDeleteFailureShowsMessage() = runTest {
        val backend = FakeDebts(GroupDFixtures.debts).apply { failDelete = true }
        val vm = DebtsViewModel(backend)
        vm.refresh(USER)
        vm.delete(vm.debts[0])
        assertEquals(3, vm.debts.size)
        assertEquals("No se pudo borrar: sin red", vm.errorMessage)
    }

    @Test fun payingNeverExceedsBalanceAndCelebratesPayoff() = runTest {
        val backend = FakeDebts(GroupDFixtures.debts)
        val vm = DebtsViewModel(backend)
        vm.pay(GroupDFixtures.debts[2], BigDecimal(2000), "a1", USER)
        assertEquals("d3", backend.paid?.first)
        assertDec("890", backend.paid?.second)
        assertEquals("¡Deuda pagada!", CelebrationCenter.event.value?.title)
    }

    @Test fun partialPaymentDoesNotCelebrate() = runTest {
        val vm = DebtsViewModel(FakeDebts(GroupDFixtures.debts))
        vm.pay(GroupDFixtures.debts[0], BigDecimal(100), "a1", USER)
        assertNull(CelebrationCenter.event.value)
    }

    @Test fun quickPaymentDefaults() {
        val active = QuickDebtPaymentLogic.activeDebts(GroupDFixtures.debts + debt("x", "Pagada", "0", status = DebtStatus.PAID_OFF))
        assertEquals(3, active.size)
        assertEquals("d2", QuickDebtPaymentLogic.defaultDebtId(active, "d2"))
        assertEquals("d1", QuickDebtPaymentLogic.defaultDebtId(active, "nope"))
        val sources = QuickDebtPaymentLogic.sourceAccounts(GroupDFixtures.accounts)
        assertEquals(listOf("a1", "a2"), sources.map { it.id })
        assertEquals("a2", QuickDebtPaymentLogic.defaultAccountId(sources, "A2"))
        assertEquals("a1", QuickDebtPaymentLogic.defaultAccountId(sources, null))
        val onlyReserve = listOf(account("s", "Ahorro", AccountType.SAVINGS, "10"))
        assertEquals("s", QuickDebtPaymentLogic.defaultAccountId(onlyReserve, null))
        assertEquals("12.35", QuickDebtPaymentLogic.amountText(BigDecimal("12.345")))
        assertEquals("62", QuickDebtPaymentLogic.amountText(BigDecimal("62.00")))
    }

    @Test fun creditCardDraftFromDebtShowsAnnualRate() {
        val draft = CreditCardFieldsDraft.from(GroupDFixtures.debts[0])
        assertEquals("30", draft.rateText)
        assertTrue(draft.hasPaymentDay)
        assertEquals(15, draft.paymentDay)
        assertTrue(draft.hasStatementDay)
        assertEquals(28, draft.statementDay)
        assertTrue(draft.paymentFooter.startsWith("Antes del corte"))
        assertTrue(draft.copy(hasStatementDay = false).paymentFooter.startsWith("Te avisamos 3 días antes"))
        assertTrue(draft.copy(hasStatementDay = false, hasPaymentDay = false).paymentFooter.startsWith("Búscala"))
    }

    @Test fun debtFreedomSimulatorTexts() {
        fun result(months: Int?, interest: Int) = DebtPayoffPlanner.Result(emptyMap(), months, BigDecimal(interest))
        val ten = BigDecimal(25)
        assertEquals(
            "Pagando $25.00 más al mes terminas 3 meses antes y te ahorras $120.00 de intereses.",
            DebtFreedomText.simulator(ten, DebtPayoffPlanner.Comparison(result(20, 500), result(17, 380))),
        )
        assertEquals(
            "Pagando $25.00 más al mes terminas en la misma fecha.",
            DebtFreedomText.simulator(ten, DebtPayoffPlanner.Comparison(result(20, 0), result(20, 0))),
        )
        assertEquals(
            "Pagando $25.00 más al mes sí terminas: en 1 año y 2 meses.",
            DebtFreedomText.simulator(ten, DebtPayoffPlanner.Comparison(result(null, 0), result(14, 0))),
        )
        assertEquals(
            "Con $25.00 más al mes todavía no alcanza para cubrir los intereses.",
            DebtFreedomText.simulator(ten, DebtPayoffPlanner.Comparison(result(null, 0), result(null, 0))),
        )
    }

    // ---------------- Ahorro ----------------

    private class FakeSavings(var goals: List<SavingsGoal>) : SavingsGoalsBackend {
        val updates = mutableListOf<Pair<BigDecimal, String>>()
        override suspend fun fetchGoals(userId: String) = goals
        override suspend fun add(new: NewSavingsGoal) = goal("n", new.name, new.emoji, new.targetAmount.toPlainString(), "0", new.targetDate)
        override suspend fun delete(goalId: String) {}
        override suspend fun update(goal: SavingsGoal, name: String, emoji: String, targetAmount: BigDecimal, targetDate: String, accountId: String?): SavingsGoal {
            updates += targetAmount to targetDate
            return goal.copy(name = name, emoji = emoji, targetAmount = targetAmount, targetDate = targetDate)
        }
        override suspend fun contribute(goal: SavingsGoal, amount: BigDecimal, userId: String) = goal.copy(currentAmount = goal.currentAmount + amount)
        override suspend fun fetchAccounts(userId: String) = GroupDFixtures.accounts
    }

    @Test fun reachingAGoalCelebrates() = runTest {
        val car = goal("g1", "Carro", "🚗", "1000", "900", "2027-06-01")
        val vm = SavingsGoalsViewModel(FakeSavings(listOf(car)))
        vm.refresh(USER)
        vm.contribute(car, BigDecimal(100), USER)
        assertDec("1000", vm.goals[0].currentAmount)
        assertEquals("¡Meta cumplida!", CelebrationCenter.event.value?.title)
        assertEquals("Llegaste a tu meta «Carro». Tu yo del futuro te lo agradece.", CelebrationCenter.event.value?.message)
    }

    @Test fun contributionBelowTargetDoesNotCelebrate() = runTest {
        val car = goal("g1", "Carro", "🚗", "1000", "100", "2027-06-01")
        val vm = SavingsGoalsViewModel(FakeSavings(listOf(car)))
        vm.refresh(USER)
        vm.contribute(car, BigDecimal(100), USER)
        assertNull(CelebrationCenter.event.value)
    }

    @Test fun emergencyFundCelebratesStepAndRaisesTarget() = runTest {
        EmergencyFund.saveMonthlySpending(BigDecimal(1000), USER)
        val fund = goal("e1", "Fondo de emergencia", "🛟", "500", "400", "2026-01-01")
        val backend = FakeSavings(listOf(fund))
        val vm = SavingsGoalsViewModel(backend)
        vm.refresh(USER)
        vm.contribute(fund, BigDecimal(100), USER)
        assertEquals("¡Escalón 1 de 4!", CelebrationCenter.event.value?.title)
        assertEquals(
            "Ya tienes $500.00 en tu fondo de emergencia. Siguiente escalón: 1 mes de gastos ($1,000.00).",
            CelebrationCenter.event.value?.message,
        )
        assertEquals(1, backend.updates.size)
        assertDec("1000", backend.updates[0].first)
        // Fecha pasada → al menos 3 meses desde hoy.
        assertTrue(SavingsGoalDateFormat.date(backend.updates[0].second) > Instant.now().plusSeconds(80L * 86_400))
        assertDec("1000", vm.goals[0].targetAmount)
    }

    @Test fun pendingRoundUpReadsStore() {
        assertDec("0", SavingsGoalsViewModel.pendingRoundUp(USER))
        MonAviStores.standard.putString(SavingsAutomation.pendingKey(USER), "3.4")
        assertDec("3.4", SavingsGoalsViewModel.pendingRoundUp(USER))
    }

    @Test fun goalDraftMonthsAndMonthly() {
        val today = LocalDate.of(2026, 12, 9)
        val draft = SavingsGoalDraft(name = "Viaje", targetAmountText = "600", targetDate = LocalDate.of(2027, 6, 9))
        assertEquals(6, draft.monthsRemaining(today))
        assertEquals(7, draft.copy(targetDate = LocalDate.of(2027, 6, 10)).monthsRemaining(today))
        assertEquals(1, draft.copy(targetDate = today).monthsRemaining(today))
        assertDec("100", draft.monthlyContributionNeeded(BigDecimal.ZERO, today))
        assertDec("50", draft.monthlyContributionNeeded(BigDecimal(300), today))
        assertDec("0", draft.monthlyContributionNeeded(BigDecimal(700), today))
        assertTrue(draft.canSave)
        assertFalse(draft.copy(name = "").canSave)
        assertNull(draft.affordabilityWarning(null, emptyList(), null, today))
    }

    @Test fun goalDraftFromGoal() {
        val draft = SavingsGoalDraft.from(goal("g", "TV", "📺", "450.50", "0", "2027-03-15", accountId = "a2"))
        assertEquals("450.5", draft.targetAmountText)
        assertEquals(LocalDate.of(2027, 3, 15), draft.targetDate)
        assertEquals("a2", draft.accountId)
    }

    @Test fun challengesJoinLeaveAndProgress() {
        val now = Instant.parse("2026-12-09T15:00:00Z")
        var state = SavingsChallengesLogic.join(SavingsChallengeState(weeks = mapOf(1 to 1L)), SavingsChallenge.WEEKS52, now)
        assertTrue(state.weeks.isEmpty())
        assertEquals(now.toEpochMilli(), state.started[SavingsChallenge.WEEKS52])
        state = state.copy(weeks = mapOf(1 to now.toEpochMilli(), 2 to now.toEpochMilli()))
        val weeks = SavingsChallengesLogic.progress(SavingsChallenge.WEEKS52, now, state, emptyList(), emptyList(), now)
        assertEquals("2 de 52 semanas · $3.00 apartados", weeks.label)
        assertEquals(2.0 / 52, weeks.value, 1e-9)

        val start = Instant.parse("2026-11-01T15:00:00Z")
        val delivery = SavingsChallengesLogic.progress(SavingsChallenge.NO_DELIVERY30, start, state, emptyList(), emptyList(), now)
        assertTrue(delivery.label.endsWith("de 30 días sin delivery"))
        assertEquals(1.0, delivery.value, 1e-9)

        val left = SavingsChallengesLogic.leave(state, SavingsChallenge.WEEKS52)
        assertNull(left.started[SavingsChallenge.WEEKS52])
        assertTrue(left.weeks.isEmpty())
    }

    // ---------------- Análisis ----------------

    @Test fun spendingRangesThisMonthAndLast3() {
        val now = Instant.parse("2026-12-09T15:00:00Z")
        val (current, previous) = SpendingInsightsMath.ranges(SpendingPeriod.THIS_MONTH, now, panama)
        assertEquals(Instant.parse("2026-12-01T05:00:00Z"), current.start)
        assertEquals(Instant.parse("2026-11-01T05:00:00Z"), previous.start)
        assertEquals(current.start, previous.end)
        val (c3, p3) = SpendingInsightsMath.ranges(SpendingPeriod.LAST_3_MONTHS, now, panama)
        assertEquals(Instant.parse("2026-09-01T05:00:00Z"), c3.start)
        assertEquals(Instant.parse("2026-06-01T05:00:00Z"), p3.start)
    }

    @Test fun spendingGroupsAndCompares() {
        val now = Instant.parse("2026-12-09T15:00:00Z")
        val rows = listOf(
            expense("1", "-30", "comida", Instant.parse("2026-12-02T15:00:00Z")),
            expense("2", "-20", "comida", Instant.parse("2026-12-05T15:00:00Z")),
            expense("3", "-40", "comida", Instant.parse("2026-11-10T15:00:00Z")),
            expense("4", "-80", "transporte", Instant.parse("2026-12-03T15:00:00Z")),
            expense("5", "-10", null, Instant.parse("2026-12-04T15:00:00Z")),
            expense("6", "-99", "ocio", Instant.parse("2026-11-04T15:00:00Z")),
            expense("7", "500", "salario", Instant.parse("2026-12-04T15:00:00Z"), type = app.monavi.data.model.MovementType.INGRESO),
        )
        val spends = SpendingInsightsMath.categorySpends(rows, SpendingPeriod.THIS_MONTH, now, panama)
        assertEquals(listOf("transporte", "comida", "Otro"), spends.map { it.category })
        assertDec("50", spends[1].total)
        assertDec("25", spends[1].deltaPercent)
        assertNull(spends[0].deltaPercent)
        assertEquals("+25% vs anterior", SpendingInsightsMath.deltaText(spends[1].deltaPercent!!))
        assertEquals("-50% vs anterior", SpendingInsightsMath.deltaText(BigDecimal(-50)))
    }

    @Test fun spendingViewModelPercentAndTop() = runTest {
        val now = Instant.parse("2026-12-09T15:00:00Z")
        val rows = listOf(
            expense("1", "-25", "comida", Instant.parse("2026-12-02T15:00:00Z")),
            expense("2", "-75", "transporte", Instant.parse("2026-12-02T15:00:00Z")),
        )
        val vm = SpendingInsightsViewModel(fetch = { rows }, clock = { now })
        vm.refresh(USER)
        assertDec("100", vm.totalSpend)
        assertEquals("transporte", vm.topCategories.first().category)
        assertDec("25", vm.percent(vm.categorySpends.last()))
        vm.selectPeriod(SpendingPeriod.LAST_3_MONTHS)
        assertEquals(2, vm.categorySpends.size)
    }

    private class FakeInsights(var consent: Boolean = true) : InsightsBackend {
        var insights = listOf(
            AIInsight("i1", USER, InsightKind.SPENDING, "Comida", "Gastas más en comida.", false, Instant.EPOCH),
            AIInsight("i2", USER, InsightKind.SAVING, "Ahorro", "Vas bien.", false, Instant.EPOCH),
        )
        var generated = 0
        var dismissed = mutableListOf<String>()
        var askError: Throwable? = null
        var voiceResponse = AskFinancesResponse("Gastaste $120 en comida.", 120.0, listOf(AskFinancesResponse.Item("comida", 120.0), AskFinancesResponse.Item("ocio", 0.0)))
        override suspend fun fetchInsights(userId: String) = insights
        override suspend fun dismiss(insightId: String) { dismissed += insightId }
        override suspend fun generate(userId: String) { generated++ }
        override suspend fun ask(userId: String, question: String): AskFinancesResponse {
            askError?.let { throw it }
            return AskFinancesResponse("Respuesta a: $question")
        }
        override suspend fun askByVoice(question: String): AskFinancesResponse {
            askError?.let { throw it }
            return voiceResponse
        }
        override suspend fun fetchAskQuota(): AIQuotaEntry? = AIQuotaEntry(used = 3, limit = 100, remaining = 97, period = "month")
        override suspend fun requestConsent() = consent
        override fun friendlyAIError(error: Throwable, action: String) = "No se pudo $action. Intenta de nuevo más tarde."
        override fun serverMessage(error: Throwable): String? = null
    }

    @Test fun insightsDeclinedConsentShowsMessage() = runTest {
        val backend = FakeInsights(consent = false)
        val vm = InsightsViewModel(backend)
        vm.generateInsights(USER)
        assertEquals(0, backend.generated)
        assertEquals(AIConsentCenter.declinedMessage, vm.errorMessage)
        vm.errorMessage = null
        vm.ask(USER, "¿cuánto gasté?")
        assertEquals(AIConsentCenter.declinedMessage, vm.errorMessage)
    }

    @Test fun insightsAskGenerateDismiss() = runTest {
        val backend = FakeInsights()
        val vm = InsightsViewModel(backend)
        vm.ask(USER, "   ")
        assertNull(vm.lastAnswer)
        vm.ask(USER, "hola")
        assertEquals("Respuesta a: hola", vm.lastAnswer)
        vm.clearAnswer()
        assertNull(vm.lastAnswer)
        vm.generateInsights(USER)
        assertEquals(1, backend.generated)
        assertEquals(2, vm.insights.size)
        vm.dismiss(vm.insights[0])
        assertEquals(listOf("i2"), vm.insights.map { it.id })
        assertEquals(listOf("i1"), backend.dismissed)
        vm.refreshAskQuota()
        assertEquals("Te quedan 97 preguntas este mes", vm.askQuota?.askCaption)
    }

    @Test fun insightsAskFailureIsFriendly() = runTest {
        val backend = FakeInsights().apply { askError = IllegalStateException("500") }
        val vm = InsightsViewModel(backend)
        vm.ask(USER, "hola")
        assertEquals("No se pudo responder tu pregunta. Intenta de nuevo más tarde.", vm.errorMessage)
        assertFalse(vm.isAsking)
    }

    @Test fun voiceQuestionAnswers() = runTest {
        val answerer = VoiceQuestionAnswerer(FakeInsights())
        val result = answerer.answer("¿cuánto gasté en comida?") as VoiceQuestionAnswerer.Result.Answered
        assertEquals("Gastaste $120 en comida.", result.answer.answer)
        assertDec("120.0", result.answer.total)
        assertEquals(listOf("comida"), result.answer.breakdown.map { it.category })
    }

    @Test fun voiceQuestionFailures() = runTest {
        val denied = VoiceQuestionAnswerer(FakeInsights(consent = false)).answer("x") as VoiceQuestionAnswerer.Result.Failed
        assertTrue(denied.message.startsWith("Para responder preguntas necesito tu permiso de IA."))
        val empty = VoiceQuestionAnswerer(FakeInsights().apply { voiceResponse = AskFinancesResponse("  ") }).answer("x") as VoiceQuestionAnswerer.Result.Failed
        assertEquals("No pude responder tu pregunta. Intenta decirla de otra forma.", empty.message)
        val offline = VoiceQuestionAnswerer(FakeInsights().apply { askError = RuntimeException() }).answer("x") as VoiceQuestionAnswerer.Result.Failed
        assertEquals("No pude responder tu pregunta ahora. Revisa tu conexión e intenta de nuevo.", offline.message)
    }

    @Test fun consentWithoutHostIsDenied() = runTest {
        AIConsentCenter.setCached(true, USER)
        assertTrue(AIConsentCenter.requestIfNeeded(USER))
        AIConsentCenter.setCached(false, USER)
        assertFalse(AIConsentCenter.requestIfNeeded(USER))
    }

    // ---------------- Niveles ----------------

    private class FakeLevels(val serverXP: Int?) : LevelsBackend {
        var fail = false
        override suspend fun fetchTransactions(userId: String): List<FinanceTransaction> {
            if (fail) error("x")
            return emptyList()
        }
        override suspend fun fetchBudgets(userId: String) = emptyList<Budget>()
        override suspend fun fetchGoals(userId: String) = listOf(goal("g1", "Carro", "🚗", "1000", "0", "2027-06-01"))
        override suspend fun fetchContributions(userId: String) = emptyList<SavingsContribution>()
        override suspend fun verifiedReceiptDates(userId: String) = emptyList<Instant>()
        override suspend fun serverTotalXP(userId: String) = serverXP
        override suspend fun habitPointsThisMonth(userId: String) = 120
    }

    @Test fun levelsUsesServerTotals() = runTest {
        val vm = LevelsViewModel(FakeLevels(serverXP = 650))
        vm.refresh(USER)
        assertEquals(650, vm.progress?.totalXP)
        assertEquals(120, vm.progress?.xpThisMonth)
        assertTrue(vm.progress?.isFromServer == true)
        assertEquals(setOf("g1"), vm.goalsById.keys)
    }

    @Test fun levelsFallsBackToLocal() = runTest {
        val vm = LevelsViewModel(FakeLevels(serverXP = null))
        vm.refresh(USER)
        assertEquals(0, vm.progress?.totalXP)
        assertFalse(vm.progress?.isFromServer == true)
    }

    @Test fun levelsErrorMessage() = runTest {
        val vm = LevelsViewModel(FakeLevels(null).apply { fail = true })
        vm.refresh(USER)
        assertEquals("No se pudo cargar tu nivel. Intenta de nuevo más tarde.", vm.errorMessage)
        assertNull(vm.progress)
    }

    @Test fun levelsMaturesText() {
        assertEquals("Madura el 9 dic", maturesText(Instant.parse("2026-12-09T15:00:00Z"), ZoneId.of("America/Panama")))
        assertEquals(HabitEngine.Rules.monthlyXPCap, 400)
    }
}
