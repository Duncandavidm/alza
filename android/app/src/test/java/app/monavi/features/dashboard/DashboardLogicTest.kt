package app.monavi.features.dashboard

import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.MonAviStores
import app.monavi.core.PrimaryAccount
import app.monavi.core.ReviewPrompter
import app.monavi.core.savings.SavingsAutomation
import app.monavi.data.model.AccountType
import app.monavi.data.model.MovementType
import app.monavi.data.model.ParsedVoiceTransaction
import app.monavi.data.model.TransactionCategory
import app.monavi.data.model.UserCategory
import app.monavi.data.model.UserCategoryKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardLogicTest {
    private lateinit var store: InMemoryKeyValueStore
    private lateinit var backend: FakeDashboardBackend

    @Before
    fun setUp() {
        store = InMemoryKeyValueStore()
        MonAviStores.standard = store
        PrimaryAccount.store = store
        backend = FakeDashboardBackend()
    }

    private fun model() = DayJournalModel(backend, store, clock = { T0 })

    // ---- Anotar movimiento

    @Test
    fun quickAddUsesPrimaryAccountAndBlocksSpendingMoneyThatIsNotThere() {
        val model = model()
        model.accounts = listOf(account("a1", "Banco", balance = "50"), account("a2", "Efectivo", AccountType.CASH, balance = "200"))
        val state = QuickAddState(model, store = store)
        assertEquals("a1", state.accountId)
        state.amountText = "80"
        assertEquals(BigDecimal("-30"), state.balanceAfterSave)
        assertEquals(QuickAddHint.Tone.Alert, state.balanceHint?.tone)
        assertEquals("«Banco» quedaría en -$30.00. ¿De dónde sale este dinero?", state.balanceHint?.text)
        assertEquals(listOf("a2"), state.alternativeAccounts.map { it.id })
        assertTrue(state.noMoneyMessage.startsWith("«Banco» tiene $50.00 y este gasto es de $80.00: quedaría en -$30.00."))
        state.negativeConfirmed = true
        state.selectedAccountId = "a2"
        assertFalse("cambiar la cuenta vuelve a preguntar", state.negativeConfirmed)
        assertNull(state.balanceAfterSave?.takeIf { it.signum() < 0 })
    }

    @Test
    fun quickAddWarnsWhenAlmostEmptyAndAboutCardCredit() {
        val model = model()
        model.accounts = listOf(account("a1", "Banco", balance = "100"), account("c1", "Visa", AccountType.CREDIT_CARD, balance = "-600", debtId = "d1"))
        model.debts = listOf(debt("d1", "Visa", "600", limit = "1000"))
        val state = QuickAddState(model, store = store)
        state.amountText = "95"
        assertEquals("Te quedarían solo $5.00 en «Banco».", state.balanceHint?.text)
        state.selectedAccountId = "c1"
        assertNull("las tarjetas no usan el aviso de saldo", state.balanceHint)
        state.amountText = "150"
        assertEquals("Te quedarían $250.00 de cupo: estarías usando más del 70% de tu tarjeta.", state.creditHint?.text)
        state.amountText = "500"
        assertEquals(QuickAddHint.Tone.Red, state.creditHint?.tone)
        state.amountText = ""
        assertEquals("Cupo disponible: $400.00 de $1,000.00", state.creditHint?.text)
        assertEquals("Visa · disponible $400.00", state.accountMenuTitle(model.accounts[1]))
        assertEquals("Banco · $100.00", state.accountMenuTitle(model.accounts[0]))
    }

    @Test
    fun chipChoicesPutSelectedFirstAndCustomAfterBuiltIns() {
        val model = model()
        val state = QuickAddState(model, store = store)
        state.userCategories = listOf(
            UserCategory("u1", name = "Mascota", emoji = "🐶", kind = UserCategoryKind.GASTO),
            UserCategory("u2", name = "Propinas", emoji = "💵", kind = UserCategoryKind.INGRESO),
        )
        val expense = state.chipChoices
        assertEquals(9, expense.size)
        assertEquals("Mascota", expense.last().storedValue)
        assertFalse(expense.any { it.storedValue == TransactionCategory.INCOME.raw })
        state.setType(MovementType.INGRESO)
        val income = state.chipChoices.map { it.storedValue }
        assertEquals(listOf(TransactionCategory.INCOME, TransactionCategory.GIFTS, TransactionCategory.SAVINGS, TransactionCategory.OTHER).map { it.raw } + "Propinas", income)
        state.selectCategory(CategoryChoice.BuiltIn(TransactionCategory.FOOD))
        assertEquals(TransactionCategory.FOOD.raw, state.chipChoices.first().storedValue)
        assertTrue(state.userPickedCategory)
    }

    @Test
    fun suggestionUsesHistoryThenCustomNameThenKeywords() = runTest {
        val model = model()
        val state = QuickAddState(model, scope = this, store = store)
        state.userCategories = listOf(UserCategory("u1", name = "Mascota", emoji = "🐶"))
        assertEquals("Mascota", state.suggestedCategory("comida de la mascota", false)?.storedValue)
        assertEquals(CategoryChoice.BuiltIn(TransactionCategory.FOOD), state.suggestedCategory("almuerzo", false))
        backend.recent = mutableListOf(tx("h1", "-5", category = TransactionCategory.TRANSPORT.raw, description = "almuerzo"))
        state.loadSupport(backend, USER)
        assertEquals(CategoryChoice.BuiltIn(TransactionCategory.TRANSPORT), state.suggestedCategory("almuerzo", false))

        // Debounce de 0.4 s al escribir; una elección manual ya no se pisa.
        state.description = "almuerzo"
        advanceTimeBy(300); runCurrent()
        assertNull(state.category)
        advanceTimeBy(200); runCurrent()
        assertEquals(CategoryChoice.BuiltIn(TransactionCategory.TRANSPORT), state.category)
        state.selectCategory(CategoryChoice.BuiltIn(TransactionCategory.GIFTS))
        state.description = "almuerzo con amigos"
        advanceTimeBy(500); runCurrent()
        assertEquals(CategoryChoice.BuiltIn(TransactionCategory.GIFTS), state.category)
    }

    @Test
    fun editingInvoiceMovementLocksAmountAndMapsOldTypes() {
        val model = model()
        val invoice = tx("t1", "-12.50", category = "Mascota", description = "Croquetas", cufe = "CUFE")
        val state = QuickAddState(model, existing = invoice, store = store)
        assertTrue(state.isInvoiceLocked)
        assertEquals("12.5", state.amountText)
        assertEquals(CategoryChoice.Custom("Mascota", "🏷️"), state.category)
        val supplier = QuickAddState(model, existing = tx("t2", "-30", type = MovementType.PAGO_PROVEEDOR), store = store)
        assertEquals(MovementType.GASTO, supplier.movementType)
        assertEquals(CategoryChoice.BuiltIn(TransactionCategory.SUPPLIERS), supplier.category)
        assertNull("una edición no avisa de saldo", supplier.balanceAfterSave)
    }

    @Test
    fun voiceFillsTheFormAndIncomeFirstResets() {
        val model = model()
        val state = QuickAddState(model, store = store)
        state.applyVoice(ParsedVoiceTransaction(12.0, "almuerzo", MovementType.GASTO, TransactionCategory.FOOD.raw))
        assertEquals("12", state.amountText)
        assertEquals("almuerzo", state.description)
        assertEquals(CategoryChoice.BuiltIn(TransactionCategory.FOOD), state.category)
        state.applyVoice(ParsedVoiceTransaction(7.5, "taxi", MovementType.TRANSFERENCIA))
        assertEquals("7.50", state.amountText)
        assertEquals(CategoryChoice.BuiltIn(TransactionCategory.TRANSFERS), state.category)
        assertFalse("una transferencia no pide factura", state.isRealExpense)
        state.startIncomeFirst()
        assertEquals(MovementType.INGRESO, state.movementType)
        assertEquals("", state.amountText)
        assertNull(state.category)
        assertNotNull(state.guardNote)
    }

    @Test
    fun hasScannedInvoiceReadsReviewMoments() {
        val state = QuickAddState(model(), store = store)
        assertFalse(state.hasScannedInvoiceBefore)
        store.putString(ReviewPrompter.MOMENTS_KEY, "[\"firstInvoice\"]")
        assertTrue(state.hasScannedInvoiceBefore)
    }

    @Test
    fun quickAddSavesAndUpdatesBalances() = runTest {
        val model = model()
        model.accounts = listOf(account("a1", "Banco", balance = "100"))
        val created = model.quickAdd(USER, "a1", BigDecimal("20"), "", MovementType.GASTO, TransactionCategory.FOOD.raw)
        assertEquals(BigDecimal("-20"), created.amount)
        assertNull("sin descripción se guarda null", backend.added.single().description)
        assertEquals(BigDecimal("80"), model.accounts.single().balance)
        assertEquals(listOf(created), model.transactions)
        model.updateTransaction(created, BigDecimal("25"), MovementType.GASTO, null, "Súper")
        assertEquals(BigDecimal("75"), model.accounts.single().balance)
        assertEquals("Súper", model.transactions.single().description)
    }

    // ---- Hoy

    @Test
    fun totalsAndWarningsDismissal() = runTest {
        val model = model()
        model.transactions = listOf(tx("t1", "50"), tx("t2", "-20"), tx("t3", "-5"))
        assertEquals(BigDecimal("25"), model.todayNet)
        assertEquals(BigDecimal("25"), model.todayExpense)
        model.budgets = listOf(budget("b1", TransactionCategory.FOOD.raw, "100", "130"), budget("b2", TransactionCategory.TRANSPORT.raw, "50", "10"))
        assertEquals(BigDecimal("30"), model.totalOverBudget)
        model.accounts = listOf(account("a1", "Banco", balance = "-40"))
        val warning = model.visibleWarnings().first { it.id.startsWith("negative-") }
        model.dismissGuard(warning)
        assertFalse(model.visibleWarnings().any { it.id == warning.id })
    }

    @Test
    fun primaryPromptNeedsTwoEverydayAccountsAndCanBeHidden() {
        val model = model()
        model.accounts = listOf(account("a1", "Banco"), account("s1", "Ahorros", AccountType.SAVINGS))
        assertNull(model.primaryPromptAccount)
        model.accounts = model.accounts + account("a2", "Efectivo", AccountType.CASH)
        model.suggestedPrimaryId = "a2"
        assertEquals("a2", model.primaryPromptAccount?.id)
        model.dismissPrimaryPrompt()
        assertNull(model.primaryPromptAccount)
    }

    @Test
    fun closingDayIsRememberedPerDay() = runTest {
        val model = model()
        backend.day = mutableListOf(tx("t1", "40"), tx("t2", "-10"))
        backend.nets = listOf(BigDecimal("5"), BigDecimal("8"))
        model.refresh(USER)
        val summary = model.closeDaySummary(USER)
        assertEquals(BigDecimal("40"), summary?.income)
        assertEquals(BigDecimal("10"), summary?.expense)
        assertNull(summary?.headline)
        assertTrue(model.isDayClosed(USER, T0))
    }

    @Test
    fun welcomeMissionClaimMessage() = runTest {
        val model = model()
        backend.claim = backend.claim.copy(kind = "cupon", reward = "un café", merchant = "Café Unido")
        assertEquals("Te ganaste un café en Café Unido. Lo tienes en «Mis canjes».", model.claimWelcomeMission().getOrNull())
        backend.claim = backend.claim.copy(ok = false, error = "Ya reclamado")
        assertEquals("Ya reclamado", model.claimWelcomeMission().exceptionOrNull()?.message)
    }

    @Test
    fun budgetCelebrationOnlyOncePerMonth() = runTest {
        val model = model()
        backend.withinBudgets = true
        assertEquals("Cerraste noviembre dentro de todos tus presupuestos. ¡Así se hace!", model.lastMonthCelebration(USER))
        assertNull(model.lastMonthCelebration(USER))
    }

    // ---- Voz

    @Test
    fun voiceDebtMatcherPrefersNamedCreditorThenCards() {
        val debts = listOf(debt("d1", "Préstamo carro", "3000"), debt("d2", "Visa Banistmo", "500", limit = "1000"), debt("d3", "Mastercard BAC", "200", limit = "800"))
        assertEquals("d3", VoiceDebtMatcher.match("la tarjeta del bac", debts)?.id)
        assertEquals("d1", VoiceDebtMatcher.match("el préstamo", debts)?.id)
        assertEquals("d2", VoiceDebtMatcher.match("la tarjeta", debts)?.id)
        assertEquals("d2", VoiceDebtMatcher.match(null, debts)?.id)
        assertNull(VoiceDebtMatcher.match("visa", emptyList()))
    }

    @Test
    fun recognizerAsksQuestionsParsesSimplePhrasesAndNeedsConsentForAi() = runTest {
        val engine = object : SpeechEngine {
            override val isAvailable = true
            override fun start(onPartial: (String) -> Unit, onEndOfSpeech: () -> Unit, onError: (VoiceError) -> Unit) {}
            override fun stop() {}
            override fun cancel() {}
        }
        val recognizer = VoiceTransactionRecognizer(engine, backend, { USER }, TestScope(testScheduler))
        assertNull(recognizer.interpret(""))
        assertEquals(VoiceError.EmptyTranscript.message, recognizer.errorMessage)

        assertNull(recognizer.interpret("¿cuánto gasté en súper este mes?"))
        assertEquals(1, backend.askCalls)
        assertEquals("Gastaste $45 en súper este mes.", recognizer.answer?.answer)

        val simple = recognizer.interpret("gasté 12 en almuerzo")
        assertEquals(12.0, simple?.amount ?: 0.0, 0.001)
        assertEquals(0, backend.parseCalls)

        backend.aiConsent = false
        assertNull(recognizer.interpret("ayer en la noche me tomé unas cervezas con los del trabajo por como veinte"))
        assertTrue(recognizer.errorMessage!!.startsWith("Sin permiso de IA"))
        backend.aiConsent = true
        backend.parsed = ParsedVoiceTransaction(20.0, "cervezas", MovementType.GASTO)
        assertEquals("cervezas", recognizer.interpret("ayer en la noche me tomé unas cervezas con los del trabajo por como veinte")?.description)
    }

    // ---- Cuentas

    @Test
    fun transferDefaultsAndAccountTexts() {
        val accounts = listOf(account("a1", "Banco", balance = "100"), account("s1", "Ahorros", AccountType.SAVINGS, balance = "300"), account("c1", "Visa", AccountType.CREDIT_CARD, balance = "-50"))
        val source = TransferDefaults.source(accounts, null)
        assertEquals("s1", source?.id)
        assertEquals("a1", TransferDefaults.destination(accounts, source)?.id)
        assertEquals("Ahorros queda en $250.00 y Banco sube $50.00.", TransferDefaults.footer(source, accounts[0], BigDecimal("50")))
        assertEquals("Ahorros queda en \$0 y Banco sube $300.00.", TransferDefaults.footer(source, accounts[0], BigDecimal("300")))
        assertEquals(
            "Tiene 1 movimiento. Puedes pasarlo a otra cuenta para no perder tu historial (el saldo de esa cuenta no cambia). Su saldo deja de contarse; si ese dinero sigue existiendo, pásalo antes con «Pasar a otra cuenta». Esto no se puede deshacer.",
            deleteAccountMessage(accounts[0], 1),
        )
        assertEquals("Esto no se puede deshacer.", deleteAccountMessage(accounts[2], 0))
        val model = AccountsModel(backend)
        model.accounts = accounts + account("l1", "Préstamo", AccountType.LOAN, balance = "1000")
        assertEquals(BigDecimal("-650"), model.totalBalance)
    }

    // ---- Págate primero

    @Test
    fun payYourselfFirstOfferAcceptAndNeverAsk() = runTest {
        backend.goals = listOf(goal("g1", "Viaje", "✈️", "1000", "100"))
        val center = SavingsAutomationCenter(backend, store, offerDelayMillis = 0)
        center.prepareOffer(USER, BigDecimal("50"), BigDecimal("500"))
        val offer = center.offer
        assertNotNull(offer)
        assertEquals("Entraron $500.00. Aparta el 10% para «Viaje» antes de gastarlo.", center.message(offer!!))
        CelebrationCenter.dismiss()
        center.accept(offer)
        assertNull(center.offer)
        assertEquals(BigDecimal("50"), backend.contributions.single().second)
        assertEquals("¡Te pagaste primero!", CelebrationCenter.event?.title)
        CelebrationCenter.dismiss()
        center.neverAskAgain()
        assertFalse(center.isPayYourselfFirstOn)
        assertEquals(false, store.getBoolean(SavingsAutomation.PAY_YOURSELF_FIRST_KEY))
    }

    @Test
    fun roundUpCollectsAndFlushes() = runTest {
        backend.goals = listOf(goal("g1", "Viaje", "✈️", "1000", "100"))
        store.putBoolean(SavingsAutomation.ROUND_UP_KEY, true)
        val center = SavingsAutomationCenter(backend, store)
        center.didAdd(tx("t1", "-3.40"), this)
        assertEquals(BigDecimal("0.6"), center.pendingRoundUp(USER))
        repeat(9) { center.didAdd(tx("t$it", "-0.40"), this) }
        runCurrent()
        assertEquals(BigDecimal.ZERO, center.pendingRoundUp(USER).stripTrailingZeros().let { if (it.signum() == 0) BigDecimal.ZERO else it })
        assertEquals(1, backend.contributions.size)
    }
}
