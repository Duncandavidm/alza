package app.monavi.system.widgets

import app.monavi.core.CategoryDisplay
import app.monavi.core.MonAviCalendar
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.TransactionCategory
import app.monavi.ui.theme.BudgetColorPalette
import app.monavi.ui.theme.hexString
import kotlinx.serialization.Serializable
import java.time.Instant

// Port de MonAvi/Shared/DayWidgetSnapshot.swift, MonAvi/Core/DayWidgetUpdater.swift (el armado) y
// MonAvi/Shared/BudgetWidgetSnapshot.swift + BudgetsViewModel.publishWidgetSnapshot.

/**
 * Lo que muestra el widget "Tu día": gastado hoy y en el mes, lo que te queda del mes y los
 * últimos movimientos. Lo escribe la app ([MonAviWidgets]); el widget solo lo lee.
 */
@Serializable
data class DayWidgetSnapshot(
    val todaySpent: Double,
    val todayCount: Int,
    val monthSpent: Double,
    /** Ingresos del mes menos gastos del mes; null si no hay ingresos anotados. */
    val monthLeft: Double? = null,
    val recent: List<Recent> = emptyList(),
    /** Cuándo se armó (milisegundos desde 1970), para saber si "hoy" sigue siendo hoy. */
    val updatedAt: Long,
) {
    @Serializable
    data class Recent(
        val id: String,
        val title: String,
        val emoji: String,
        val amount: Double,
        val isIncome: Boolean,
    )

    /** Si el snapshot es de otro día, "hoy" todavía no tiene movimientos. */
    fun isFromToday(now: Instant = Instant.now(), calendar: MonAviCalendar = MonAviCalendar.current): Boolean =
        calendar.isSameDay(Instant.ofEpochMilli(updatedAt), now)

    /** Gastado hoy (0 si el snapshot es de ayer o antes). */
    fun todaySpent(now: Instant, calendar: MonAviCalendar = MonAviCalendar.current): Double =
        if (isFromToday(now, calendar)) todaySpent else 0.0

    /** Movimientos de hoy (0 si el snapshot es de ayer o antes). */
    fun todayCount(now: Instant, calendar: MonAviCalendar = MonAviCalendar.current): Int =
        if (isFromToday(now, calendar)) todayCount else 0

    companion object {
        /**
         * El tipo en español (la llave que se traduce al pintar con [WidgetFormat.recentTitle]):
         * así el widget sigue el idioma de la app aunque el snapshot se haya armado en otro.
         */
        private fun movementTypeKey(type: MovementType): String = when (type) {
            MovementType.INGRESO -> "Ingreso"
            MovementType.GASTO -> "Gasto"
            MovementType.PAGO_PROVEEDOR -> "Pago a proveedor"
            MovementType.INVERSION -> "Inversión"
            MovementType.TRANSFERENCIA -> "Transferencia"
        }

        /** Cuántos movimientos recientes guarda (el tamaño grande muestra 5). */
        const val RECENT_LIMIT = 5

        /**
         * `DayWidgetUpdater.snapshot(from:now:calendar:)`. Gastos: lo que sale (sin
         * transferencias ni inversiones). Ingresos: solo los movimientos de tipo ingreso.
         * [transactions] son los del mes en curso.
         */
        fun build(transactions: List<FinanceTransaction>, now: Instant, calendar: MonAviCalendar): DayWidgetSnapshot {
            fun isExpense(t: FinanceTransaction) =
                t.amount.signum() < 0 && t.movementType != MovementType.TRANSFERENCIA && t.movementType != MovementType.INVERSION

            val today = transactions.filter { calendar.isSameDay(it.occurredAt, now) }
            val todaySpent = today.filter(::isExpense).sumOf { it.amount.negate().toDouble() }
            val monthSpent = transactions.filter(::isExpense).sumOf { it.amount.negate().toDouble() }
            val monthIncome = transactions.filter { it.movementType == MovementType.INGRESO }.sumOf { it.amount.toDouble() }

            val recent = transactions
                .sortedByDescending { it.occurredAt }
                .take(RECENT_LIMIT)
                .map { t ->
                    val title = t.description?.trim()
                    Recent(
                        id = t.id,
                        title = if (title.isNullOrEmpty()) t.category ?: movementTypeKey(t.movementType) else title,
                        emoji = TransactionCategory.fromRaw(t.category)?.emoji ?: t.movementType.emoji,
                        amount = t.amount.abs().toDouble(),
                        isIncome = t.amount.signum() > 0,
                    )
                }

            return DayWidgetSnapshot(
                todaySpent = todaySpent,
                todayCount = today.size,
                monthSpent = monthSpent,
                monthLeft = if (monthIncome > 0) monthIncome - monthSpent else null,
                recent = recent,
                updatedAt = now.toEpochMilli(),
            )
        }
    }
}

/** Lo que muestra el widget de Presupuestos: cuánto llevas gastado en cada categoría. */
@Serializable
data class BudgetWidgetSnapshot(
    val items: List<Item>,
    /** Milisegundos desde 1970. */
    val updatedAt: Long,
) {
    @Serializable
    data class Item(
        val category: String,
        val emoji: String,
        val colorHex: String,
        val spent: Double,
        val limitAmount: Double,
        val ratio: Double,
    ) {
        val isOver: Boolean get() = ratio >= 1

        /** "72%" como iOS (`Int(ratio * 100)`, trunca). */
        val percentText: String get() = "${(ratio * 100).toInt()}%"
    }

    companion object {
        /** `BudgetsViewModel.publishWidgetSnapshot()`: el color es el elegido o el de su posición. */
        fun build(progresses: List<BudgetProgress>, now: Instant = Instant.now()): BudgetWidgetSnapshot =
            BudgetWidgetSnapshot(
                items = progresses.mapIndexed { index, progress ->
                    Item(
                        category = progress.budget.category,
                        emoji = CategoryDisplay.emoji(progress.budget.category) ?: "🛍️",
                        colorHex = BudgetColorPalette.color(progress.budget.color, index).hexString(),
                        spent = progress.spent.toDouble(),
                        limitAmount = progress.budget.limitAmount.toDouble(),
                        ratio = progress.ratio,
                    )
                },
                updatedAt = now.toEpochMilli(),
            )
    }
}
