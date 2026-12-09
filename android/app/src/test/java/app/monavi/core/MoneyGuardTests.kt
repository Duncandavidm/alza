package app.monavi.core

import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

class MoneyGuardTests {
    private val calendar = panamaCalendar
    private val userId = UUID.randomUUID().toString()
    private val bankId = UUID.randomUUID().toString()

    @Before
    fun setUp() = resetCountry(AppCountry.PANAMA)

    private fun date(year: Int, month: Int, day: Int): Instant = calendar.date(year, month, day, 12)

    private fun account(name: String = "Banco", type: AccountType = AccountType.CHECKING, balance: Int, id: String? = null): Account = Account(
        id = id ?: UUID.randomUUID().toString(), userId = userId, name = name, type = type, balance = BigDecimal(balance), currency = "USD",
        createdAt = Instant.now(), updatedAt = Instant.now(), debtId = null, availableOn = null,
    )

    private fun tx(type: MovementType, amount: Int, category: String?, on: Instant): FinanceTransaction = FinanceTransaction(
        id = UUID.randomUUID().toString(), userId = userId, accountId = bankId,
        amount = if (type.isInflow) BigDecimal(amount) else BigDecimal(-amount),
        movementType = type, category = category, description = null, tags = listOf(),
        originalCurrency = null, originalAmount = null, occurredAt = on, createdAt = on,
    )

    private fun guardFor(accounts: List<Account>, transactions: List<FinanceTransaction> = listOf(), now: Instant): MoneyGuard =
        MoneyGuard(accounts = accounts, transactions = transactions, now = now, calendar = calendar, country = AppCountry.PANAMA)

    @Test
    fun testNegativeBankAccountIsTheFirstDanger() {
        val card = account("Visa", type = AccountType.CREDIT_CARD, balance = -500)
        val bank = account(balance = -40)
        val result = guardFor(listOf(card, bank), now = date(2026, 11, 20))
        assertEquals("La tarjeta en negativo es deuda, no alerta", listOf("Banco"), result.negativeAccounts.map { it.name })
        assertEquals(MoneyGuard.Warning.Severity.DANGER, result.warnings.first().severity)
        assertEquals("negative-${bank.id}", result.warnings.first().id)
    }

    @Test
    fun testSpendingMoreThanIncomeThisMonth() {
        val now = date(2026, 11, 20)
        val items = listOf(
            tx(MovementType.INGRESO, 800, null, on = date(2026, 11, 1)),
            tx(MovementType.GASTO, 900, "Comida", on = date(2026, 11, 10)),
        )
        // Con colchón de sobra (3 meses de 900), sale el aviso de gasto, no el de reservas.
        val result = guardFor(listOf(account(balance = 5000)), items, now)
        assertTrue(result.warnings.any { it.id == "overspending-month" })
    }

    @Test
    fun testSpendingWithoutIncomeAndEmptyAccountsAsksWhereTheMoneyComesFrom() {
        val items = listOf(tx(MovementType.GASTO, 120, "Comida", on = date(2026, 11, 5)))
        val card = account("Tarjeta", type = AccountType.CREDIT_CARD, balance = -120)
        val result = guardFor(listOf(account(balance = 0), card), items, now = date(2026, 11, 20))
        assertTrue(result.warnings.any { it.id == "no-income" })
    }

    @Test
    fun testMoneyInAnyAccountDoesNotAskWhereItComesFrom() {
        // Hay dinero (en ahorros, no en la principal): se sabe de dónde sale.
        val items = listOf(tx(MovementType.GASTO, 120, "Comida", on = date(2026, 11, 5)))
        val accounts = listOf(account(balance = 0), account("Ahorro", type = AccountType.SAVINGS, balance = 900))
        val result = guardFor(accounts, items, now = date(2026, 11, 20))
        assertFalse(result.warnings.any { it.id == "no-income" })
        assertFalse("900 cubre más de 3 meses de 120", result.warnings.any { it.id == "draining-reserves" })
    }

    @Test
    fun testLivingOffSavingsBelowThreeMonthsWarns() {
        val items = listOf(tx(MovementType.GASTO, 410, "Comida", on = date(2026, 11, 5)))
        val result = guardFor(listOf(account(balance = 856)), items, now = date(2026, 11, 20))
        assertFalse(result.warnings.any { it.id == "no-income" })
        assertTrue(result.warnings.any { it.id == "draining-reserves" })
    }

    @Test
    fun testOverspendingWithShortCushionPrefersReservesWarning() {
        val items = listOf(
            tx(MovementType.INGRESO, 800, null, on = date(2026, 11, 1)),
            tx(MovementType.GASTO, 900, "Comida", on = date(2026, 11, 10)),
        )
        val result = guardFor(listOf(account(balance = 100)), items, now = date(2026, 11, 20))
        assertTrue(result.warnings.any { it.id == "draining-reserves" })
    }

    @Test
    fun testLastMonthSalaryCountsBeforeThisMonthsArrives() {
        val items = listOf(
            tx(MovementType.INGRESO, 1000, null, on = date(2026, 10, 30)),
            tx(MovementType.GASTO, 200, "Comida", on = date(2026, 11, 3)),
        )
        val result = guardFor(listOf(account(balance = 800)), items, now = date(2026, 11, 4))
        assertFalse(result.warnings.any { it.id == "no-income" || it.id == "overspending-month" })
    }

    @Test
    fun testCategorySpikeAgainstAverage() {
        val items = mutableListOf<FinanceTransaction>()
        for (month in 8..10) {
            items.add(tx(MovementType.INGRESO, 2000, null, on = date(2026, month, 1)))
            items.add(tx(MovementType.GASTO, 100, "Restaurantes", on = date(2026, month, 12)))
        }
        items.add(tx(MovementType.INGRESO, 2000, null, on = date(2026, 11, 1)))
        items.add(tx(MovementType.GASTO, 190, "Restaurantes", on = date(2026, 11, 15)))
        val result = guardFor(listOf(account(balance = 1500)), items, now = date(2026, 11, 20))
        assertEquals("Restaurantes", result.categorySpikes.first().category)
        assertEquals(90, result.categorySpikes.first().percentAbove)
    }

    @Test
    fun testNormalMonthHasNoWarnings() {
        val items = mutableListOf<FinanceTransaction>()
        for (month in 8..11) {
            items.add(tx(MovementType.INGRESO, 2000, null, on = date(2026, month, 1)))
            items.add(tx(MovementType.GASTO, 300, "Supermercado", on = date(2026, month, 5)))
        }
        val result = guardFor(listOf(account(balance = 1500)), items, now = date(2026, 11, 20))
        assertTrue("${result.warnings.map { it.id }}", result.warnings.isEmpty())
    }
}
