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

/** Presupuestos, recurrentes y cuentas por pagar falsas. */
object GroupCData {
    private val t = GroupCFixtures.now

    fun budget(id: String, category: String, limit: String, period: app.monavi.data.model.BudgetPeriod = app.monavi.data.model.BudgetPeriod.MONTHLY, color: String? = null) =
        app.monavi.data.model.Budget(id, "u", category, period, BigDecimal(limit), color, t, t)

    val progresses = listOf(
        app.monavi.data.model.BudgetProgress(budget("b1", "Supermercado", "300"), BigDecimal("150.70")),
        app.monavi.data.model.BudgetProgress(budget("b2", "Comida", "60"), BigDecimal("52.25")),
        app.monavi.data.model.BudgetProgress(budget("b3", "Salir", "35"), BigDecimal("38.90")),
        app.monavi.data.model.BudgetProgress(budget("b4", "Transporte", "40", app.monavi.data.model.BudgetPeriod.WEEKLY), BigDecimal("12")),
    )

    val plan = app.monavi.core.budgets.BudgetPlanContext(
        income = BigDecimal("2000"),
        fixedByCategory = mapOf("Vivienda" to BigDecimal("650"), "Servicios" to BigDecimal("120")),
        debtMinimums = BigDecimal("80"),
    )

    /** Un plan apretado: lo básico se pasa del 60 % (sale el plan para equilibrarse). */
    val tightPlan = app.monavi.core.budgets.BudgetPlanContext(
        income = BigDecimal("1200"),
        fixedByCategory = mapOf("Vivienda" to BigDecimal("700"), "Servicios" to BigDecimal("150")),
        debtMinimums = BigDecimal("120"),
    )

    fun recurring(id: String, name: String, amount: String, category: String?, day: Int, type: MovementType = MovementType.GASTO) =
        app.monavi.data.model.RecurringTransaction(
            id = id, userId = "u", accountId = "acc-1", name = name, amount = BigDecimal(amount), movementType = type,
            category = category, dayOfMonth = day, active = true, createdAt = t, updatedAt = t,
        )

    val recurringItems = listOf(
        recurring("r1", "Salario", "1250", "Ingreso", 1, MovementType.INGRESO),
        recurring("r2", "Alquiler", "650", "Vivienda", 5),
        recurring("r3", "Netflix", "15.49", "Suscripciones", 12),
        recurring("r4", "Luz", "60", "Servicios", 18),
    )

    fun bill(id: String, name: String, amount: String, due: String, priority: app.monavi.data.model.BillPriority) =
        app.monavi.data.model.Bill(
            id = id, userId = "u", accountId = "acc-1", name = name, amount = BigDecimal(amount), dueDate = due,
            category = "Servicios", movementType = MovementType.GASTO, priority = priority,
            status = app.monavi.data.model.BillStatus.PENDIENTE, createdAt = t, updatedAt = t,
        )

    val bills = listOf(
        bill("bl1", "Recibo de luz", "64.20", "2026-12-15", app.monavi.data.model.BillPriority.ALTA),
        bill("bl2", "Internet", "39.99", "2026-12-04", app.monavi.data.model.BillPriority.CRITICA),
        bill("bl3", "Seguro del carro", "120", "2026-12-28", app.monavi.data.model.BillPriority.NORMAL),
    )

    val adviceItems = listOf(
        app.monavi.data.model.PaymentAdviceItem("a1", "bill", 1, "Ya venció y genera recargo.", "Internet", 39.99, "Venció hace 4 días", "acc-1", "gasto"),
        app.monavi.data.model.PaymentAdviceItem("a2", "bill", 2, "Prioridad alta: es un servicio básico.", "Recibo de luz", 64.20, "Vence en 7 días", "acc-1", "gasto"),
        app.monavi.data.model.PaymentAdviceItem("a3", "recurring", 3, "Puede esperar a tu próximo ingreso.", "Netflix", 15.49, "Día 12", "acc-1", "gasto"),
    )
}
