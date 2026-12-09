package app.monavi.core.categories

import app.monavi.data.model.TransactionCategory

/**
 * Parte pura de `CategoryUsageService` (MonAvi/Core/CategoryUsageService.swift):
 * ordena las categorias por uso (mas usadas primero; empate = orden de
 * `TransactionCategory`). La lectura de los movimientos recientes queda en
 * el repositorio.
 */
object CategoryUsage {
    fun sortedCategories(recentCategories: List<String?>): List<TransactionCategory> {
        val counts = HashMap<String, Int>()
        for (category in recentCategories) {
            if (category == null) continue
            counts[category] = (counts[category] ?: 0) + 1
        }
        return TransactionCategory.entries.withIndex()
            .sortedWith { lhs, rhs ->
                val l = counts[lhs.value.raw] ?: 0
                val r = counts[rhs.value.raw] ?: 0
                if (l != r) r.compareTo(l) else lhs.index.compareTo(rhs.index)
            }
            .map { it.value }
    }
}
