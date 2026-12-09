package app.monavi.data

import app.monavi.data.model.TransactionCategory
import app.monavi.data.model.UserCategory

/** Para gastos (sin Ingreso). Lista que usan las pantallas de Android. */
val TransactionCategory.Companion.expenses: List<TransactionCategory>
    get() = TransactionCategory.entries.filter { it != TransactionCategory.INCOME }

/** Para ingresos. Lista que usan las pantallas de Android. */
val TransactionCategory.Companion.incomes: List<TransactionCategory>
    get() = listOf(TransactionCategory.INCOME, TransactionCategory.SAVINGS, TransactionCategory.TRANSFERS, TransactionCategory.OTHER)

/** Emoji y color para cualquier categoría guardada (fija o propia). */
object CategoryDisplay {
    @Volatile private var custom: Map<String, UserCategory> = emptyMap()

    fun update(list: List<UserCategory>) {
        custom = list.associateBy { it.name.trim().lowercase() }
    }

    private fun builtIn(raw: String?): TransactionCategory? =
        TransactionCategory.entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) }

    fun emoji(raw: String?): String =
        builtIn(raw)?.emoji ?: custom[raw?.trim()?.lowercase()]?.emoji ?: "🏷️"

    fun color(raw: String?): Long = builtIn(raw)?.argb ?: 0xFF00A585
}
