package app.monavi.features.summary

import app.monavi.core.MonAviCalendar
import app.monavi.core.summary.SummaryCalculator
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

/** Datos falsos compartidos por las pruebas del grupo C (reloj fijo: martes 8 dic 2026, Panamá). */
object GroupCFixtures {
    val zone: ZoneId = ZoneId.of("America/Panama")
    val calendar = MonAviCalendar(zone = zone, firstWeekday = 1)
    val now: Instant = Instant.parse("2026-12-08T17:00:00Z")
    val calculator = SummaryCalculator(calendar, now)

    val accounts = listOf(
        Account("acc-1", "u", "Banco General", AccountType.CHECKING, BigDecimal("1250"), "USD", now, now),
        Account("acc-2", "u", "Visa Platinum", AccountType.CREDIT_CARD, BigDecimal("-320"), "USD", now, now),
    )

    private var seq = 0
    fun tx(
        amount: String,
        category: String?,
        description: String?,
        at: String,
        type: MovementType = MovementType.GASTO,
        account: String = "acc-1",
    ): FinanceTransaction {
        seq += 1
        val instant = Instant.parse(at)
        return FinanceTransaction(
            id = "tx-$seq",
            userId = "u",
            accountId = account,
            amount = BigDecimal(amount),
            movementType = type,
            category = category,
            description = description,
            tags = emptyList(),
            occurredAt = instant,
            createdAt = instant,
        )
    }

    val transactions: List<FinanceTransaction> by lazy {
        listOf(
            tx("86.40", "Supermercado", "Super 99", "2026-12-07T22:10:00Z"),
            tx("12.50", "Comida", "Almuerzo", "2026-12-07T17:30:00Z"),
            tx("45.00", "Transporte", "Gasolina", "2026-12-06T15:00:00Z", account = "acc-2"),
            tx("120.00", "Servicios", "Luz y agua", "2026-12-05T14:00:00Z"),
            tx("38.90", "Salir", "Cena con amigos", "2026-12-04T02:00:00Z", account = "acc-2"),
            tx("22.00", "Entretenimiento", "Cine", "2026-12-03T23:00:00Z"),
            tx("64.30", "Supermercado", null, "2026-12-02T20:00:00Z"),
            tx("9.75", "Comida", "Café", "2026-12-01T13:00:00Z"),
            tx("2500.00", "Ingreso", "Salario", "2026-12-01T12:00:00Z", type = MovementType.INGRESO),
            // Noviembre (para la comparación).
            tx("310.00", "Supermercado", null, "2026-11-12T20:00:00Z"),
            tx("150.00", "Servicios", null, "2026-11-05T20:00:00Z"),
            tx("80.00", "Comida", null, "2026-11-20T20:00:00Z"),
            tx("2400.00", "Ingreso", "Salario", "2026-11-01T12:00:00Z", type = MovementType.INGRESO),
        )
    }
}
