package app.monavi.features.onboarding

import app.monavi.core.FinancialSnapshot
import app.monavi.core.AppCountry
import app.monavi.data.model.AccountType
import app.monavi.data.model.NewAccount
import app.monavi.data.model.NewBudget
import app.monavi.data.model.NewDebt
import app.monavi.data.model.NewRecurringTransaction
import app.monavi.data.model.NewSavingsGoal
import app.monavi.data.model.OnboardingProfileUpdate
import app.monavi.data.model.RecurrenceFrequency
import app.monavi.data.model.RiskTolerance
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class OnboardingViewModelTest {
    private class FakeBackend : OnboardingBackend {
        val accounts = mutableListOf<NewAccount>()
        val recurring = mutableListOf<NewRecurringTransaction>()
        val debts = mutableListOf<NewDebt>()
        val budgets = mutableListOf<NewBudget>()
        val customCategories = mutableListOf<String>()
        val goals = mutableListOf<NewSavingsGoal>()
        var profile: OnboardingProfileUpdate? = null
        var failProfile = false

        override suspend fun addAccount(new: NewAccount): String {
            accounts += new
            return "acc-${accounts.size}"
        }
        override suspend fun addRecurring(new: NewRecurringTransaction) { recurring += new }
        override suspend fun insertDebt(new: NewDebt) { debts += new }
        override suspend fun customCategoryNames(): List<String> = listOf("Gimnasio")
        override suspend fun addCustomCategory(name: String, emoji: String) { customCategories += name }
        override suspend fun insertBudget(new: NewBudget) { budgets += new }
        override suspend fun completeOnboarding(userId: String, update: OnboardingProfileUpdate) {
            if (failProfile) error("sin red")
            profile = update
        }
        override suspend fun insertSavingsGoal(new: NewSavingsGoal) { goals += new }
    }

    private var saved = AppCountry.PANAMA
    private val backend = FakeBackend()
    private fun vm() = OnboardingViewModel(backend) { LocalDate.of(2026, 12, 9) }

    @Before fun setUp() {
        saved = AppCountry.current
        AppCountry.current = AppCountry.PANAMA
    }

    @After fun tearDown() {
        AppCountry.current = saved
    }

    @Test fun monthlyIncomeByFrequency() {
        val vm = vm()
        assertAmount(0, vm.monthlyFixedIncome)
        vm.hasFixedIncome = true
        vm.fixedIncomeAmountText = "500"
        vm.fixedIncomeFrequency = PayFrequency.BIWEEKLY
        vm.fixedIncomeDay = 15
        vm.fixedIncomeSecondDay = 30
        assertAmount(1000, vm.monthlyFixedIncome)
        // Mismo día dos veces no es quincenal.
        vm.fixedIncomeSecondDay = 15
        assertAmount(500, vm.monthlyFixedIncome)
        vm.fixedIncomeFrequency = PayFrequency.WEEKLY
        assertAmount(BigDecimal("2166.67"), vm.monthlyFixedIncome)
        vm.fixedIncomeFrequency = PayFrequency.DAILY
        assertAmount(11000, vm.monthlyFixedIncome)
        vm.fixedIncomeFrequency = PayFrequency.MONTHLY
        assertAmount(500, vm.monthlyFixedIncome)
        vm.commonBills[0].isEnabled = true
        vm.commonBills[0].amountText = "50"
        assertAmount(50, vm.monthlyFixedExpenses)
    }

    @Test fun biweeklyIncomeIsTwoMonthlyRows() {
        val vm = vm()
        vm.fixedIncomeFrequency = PayFrequency.BIWEEKLY
        vm.fixedIncomeDay = 30
        vm.fixedIncomeSecondDay = 15
        val rows = vm.fixedIncomeRecurrences("u", "a", bd(500))
        assertEquals(listOf("Salario (1ra quincena)", "Salario (2da quincena)"), rows.map { it.name })
        assertEquals(listOf(15, 30), rows.map { it.dayOfMonth })

        vm.fixedIncomeFrequency = PayFrequency.WEEKLY
        vm.fixedIncomeWeekday = 6
        val weekly = vm.fixedIncomeRecurrences("u", "a", bd(200)).single()
        assertEquals(RecurrenceFrequency.WEEKLY, weekly.frequency)
        assertEquals(6, weekly.weekday)
    }

    @Test fun snapshotUsesEverythingAnswered() {
        val vm = vm()
        vm.hasFixedIncome = true
        vm.fixedIncomeAmountText = "1500"
        vm.commonBills[1].isEnabled = true
        vm.commonBills[1].amountText = "650"
        vm.debts.add(DebtDraft("Tarjeta").apply { balanceText = "1600"; creditLimitText = "2000"; minimumPaymentText = "80" })
        vm.accountBalanceText = "300"
        val s = vm.snapshot
        assertAmount(1500, s.income)
        assertAmount(650, s.fixedExpenses)
        assertEquals(0.8, s.creditUtilization!!, 0.001)
        assertEquals(FinancialSnapshot.Health.AT_RISK, s.health)
        assertEquals(0.8, vm.debts[0].utilization!!, 0.001)
    }

    @Test fun recommendedBudgetsNeedIncome() {
        val vm = vm()
        vm.fillRecommendedBudgets()
        vm.hasFixedIncome = true
        vm.fixedIncomeAmountText = "1500"
        vm.fillRecommendedBudgets()
        val groceries = vm.budgets.first { it.builtIn == app.monavi.data.model.TransactionCategory.GROCERIES }
        assertTrue(groceries.limitText.isNotEmpty())
    }

    @Test fun finishSavesEverything() = runTest {
        val vm = vm()
        vm.fullName = "Ana"
        vm.accountName = "Banco General"
        vm.accountBalanceText = "1200.50"
        vm.extraAccounts.add(AccountDraft("Efectivo", "40"))
        vm.extraAccounts.add(AccountDraft("", "999")) // sin nombre: no se crea
        vm.hasFixedIncome = true
        vm.fixedIncomeAmountText = "1000"
        vm.fixedIncomeDay = 30
        vm.commonBills[0].isEnabled = true
        vm.commonBills[0].amountText = "45"
        vm.commonBills[2].isEnabled = true // sin monto: no se anota
        vm.subscriptions.add(CustomFixedItemDraft("Streaming", "12", 5))
        vm.debts.add(DebtDraft("Tarjeta").apply { balanceText = "900"; interestRateText = "24"; paymentDayText = "12" })
        vm.hasSavings = true
        vm.savingsAmountText = "3000"
        vm.savingsLocked = true
        vm.savingsAvailableOn = LocalDate.of(2027, 12, 1)
        vm.riskTolerance = RiskTolerance.MEDIO
        vm.budgets[0].limitText = "200"
        vm.budgets.add(BudgetDraft("Mascotas felices", "🏷️").apply { limitText = "30" })
        vm.shortTermGoals[0].text = "Fondo de emergencia"
        vm.shortTermGoals[0].amountText = "1200"

        assertTrue(vm.finish("user-1"))
        assertFalse(vm.isSaving)
        assertNull(vm.errorMessage)

        assertEquals(listOf("Banco General", "Efectivo", "Ahorros"), backend.accounts.map { it.name })
        assertEquals(AccountType.SAVINGS, backend.accounts[2].type)
        assertEquals("2027-12-01", backend.accounts[2].availableOn)
        assertAmount(BigDecimal("1200.50"), backend.accounts[0].balance)
        assertEquals(listOf("Salario / ingreso fijo", "Luz", "Streaming"), backend.recurring.map { it.name })
        assertTrue(backend.recurring.all { it.accountId == "acc-1" })
        assertEquals(12, backend.debts.single().paymentDay)
        assertAmount(2, backend.debts.single().interestRateMonthly)
        assertEquals(listOf("Mascotas felices"), backend.customCategories)
        assertEquals(2, backend.budgets.size)
        val profile = backend.profile
        assertNotNull(profile)
        assertEquals("Ana", profile!!.fullName)
        assertEquals("PA", profile.country)
        assertEquals("medio", profile.riskTolerance)
        assertEquals(listOf("Fondo de emergencia"), profile.shortTermGoals)
        assertNull(profile.longTermGoals)
        assertEquals("Fondo de emergencia", backend.goals.single().name)
    }

    @Test fun finishReportsFailure() = runTest {
        backend.failProfile = true
        val vm = vm()
        assertFalse(vm.finish("user-1"))
        assertEquals("No se pudo guardar tu información: sin red", vm.errorMessage)
        assertFalse(vm.isSaving)
    }

    @Test fun finishExplanationMentionsWhatWillBeCreated() {
        val vm = vm()
        assertEquals(
            "Al tocar Terminar creamos tu cuenta \"Cuenta principal\", y anotamos tus pagos fijos para recordártelos.",
            vm.finishExplanation,
        )
        vm.hasSavings = true
        vm.budgets[0].limitText = "100"
        assertTrue(vm.finishExplanation.contains(" y tu cuenta de ahorros"))
        assertTrue(vm.finishExplanation.endsWith(", además de tus presupuestos del mes."))
    }

    @Test fun mediumDateLooksLikeIos() {
        assertEquals("1 dic 2026", iosMediumDate(LocalDate.of(2026, 12, 1)))
    }
}
