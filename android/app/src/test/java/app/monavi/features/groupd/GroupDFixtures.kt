package app.monavi.features.groupd

import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.SavingsGoal
import java.math.BigDecimal
import java.time.Instant

/** Datos falsos de Deudas/Ahorro/Análisis/Niveles para pruebas y capturas. */
object GroupDFixtures {
    val created: Instant = Instant.parse("2026-09-01T12:00:00Z")
    const val USER = "11111111-2222-3333-4444-555555555555"

    fun debt(
        id: String,
        creditor: String,
        balance: String,
        limit: String? = null,
        rate: String? = null,
        minimum: String? = null,
        status: DebtStatus = DebtStatus.ACTIVE,
        overdue: Boolean = false,
        paymentDay: Int? = null,
        statementDay: Int? = null,
    ) = Debt(
        id = id,
        userId = USER,
        creditor = creditor,
        balance = BigDecimal(balance),
        creditLimit = limit?.let(::BigDecimal),
        interestRateMonthly = rate?.let(::BigDecimal),
        minimumPayment = minimum?.let(::BigDecimal),
        isOverdue = overdue,
        status = status,
        createdAt = created,
        updatedAt = created,
        paymentDay = paymentDay,
        statementDay = statementDay,
    )

    fun account(id: String, name: String, type: AccountType, balance: String, currency: String = "USD") =
        Account(id = id, userId = USER, name = name, type = type, balance = BigDecimal(balance), currency = currency, createdAt = created, updatedAt = created)

    fun goal(id: String, name: String, emoji: String, target: String, current: String, date: String, accountId: String? = null) =
        SavingsGoal(
            id = id, userId = USER, name = name, emoji = emoji, targetAmount = BigDecimal(target), targetDate = date,
            currentAmount = BigDecimal(current), accountId = accountId, createdAt = created, updatedAt = created,
        )

    fun expense(id: String, amount: String, category: String?, at: Instant, description: String? = null, type: MovementType = MovementType.GASTO) =
        FinanceTransaction(
            id = id, userId = USER, accountId = "acc", amount = BigDecimal(amount), movementType = type, category = category,
            description = description, tags = emptyList(), occurredAt = at, createdAt = at,
        )

    val debts = listOf(
        debt("d1", "Tarjeta Banco General", "1240.50", limit = "3000", rate = "2.5", minimum = "62", paymentDay = 15, statementDay = 28),
        debt("d2", "Préstamo personal", "4800", rate = "1.2", minimum = "180"),
        debt("d3", "Tarjeta Caja de Ahorros", "890", limit = "1000", rate = "3", minimum = "45", overdue = true),
    )

    val accounts = listOf(
        account("a1", "Cuenta corriente", AccountType.CHECKING, "1520.35"),
        account("a2", "Ahorros", AccountType.SAVINGS, "3200"),
        account("a3", "Tarjeta Banco General", AccountType.CREDIT_CARD, "-1240.50"),
    )
}
