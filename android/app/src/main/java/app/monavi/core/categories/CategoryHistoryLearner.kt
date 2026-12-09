package app.monavi.core.categories

import app.monavi.core.swiftCount
import app.monavi.core.trimSwift
import app.monavi.data.model.FinanceTransaction

// Port de MonAvi/Core/CategoryHistoryLearner.swift

/**
 * Aprende del historial del usuario: si siempre anota "Arriendo" como
 * Vivienda, la proxima vez se sugiere lo mismo. Busca primero la descripcion
 * normalizada completa y si no, la primera palabra significativa. Gana la
 * categoria mas usada; ante un empate, la mas reciente (las entradas vienen
 * de la mas nueva a la mas vieja).
 */
class CategoryHistoryLearner(entries: List<Entry>) {
    data class Entry(
        val description: String,
        /** Lo guardado en `transactions.category` (fija o propia). */
        val category: String,
        val isInflow: Boolean,
    )

    private class Tally {
        val counts = LinkedHashMap<String, Int>()
        /** Indice de la entrada mas reciente con esa categoria (menor = mas nueva). */
        val newest = HashMap<String, Int>()

        fun add(category: String, index: Int) {
            counts[category] = (counts[category] ?: 0) + 1
            if (category !in newest) newest[category] = index
        }

        val winner: String?
            get() = counts.entries.sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { newest[it.key] ?: Int.MAX_VALUE }
            ).firstOrNull()?.key
    }

    private data class Key(val text: String, val isInflow: Boolean)

    private val byDescription = HashMap<Key, Tally>()
    private val byFirstWord = HashMap<Key, Tally>()

    init {
        entries.forEachIndexed { index, entry ->
            val category = entry.category.trimSwift()
            if (category.isEmpty()) return@forEachIndexed
            val words = CategoryKeywordGuesser.normalizedWords(entry.description)
            if (words.isEmpty()) return@forEachIndexed
            byDescription.getOrPut(Key(words.joinToString(" "), entry.isInflow)) { Tally() }.add(category, index)
            firstSignificantWord(words)?.let { first ->
                byFirstWord.getOrPut(Key(first, entry.isInflow)) { Tally() }.add(category, index)
            }
        }
    }

    val isEmpty: Boolean get() = byDescription.isEmpty()

    /** La categoria (texto guardado) que el usuario suele usar para [text], o null. */
    fun category(text: String, isInflow: Boolean): String? {
        val words = CategoryKeywordGuesser.normalizedWords(text)
        if (words.isEmpty()) return null
        byDescription[Key(words.joinToString(" "), isInflow)]?.winner?.let { return it }
        val first = firstSignificantWord(words) ?: return null
        return byFirstWord[Key(first, isInflow)]?.winner
    }

    companion object {
        /** Palabras que no dicen nada del "que fue". */
        val stopwords: Set<String> = setOf(
            "de", "del", "la", "el", "los", "las", "lo", "en", "para", "por", "un", "una", "unos",
            "unas", "mi", "mis", "su", "sus", "al", "a", "y", "con", "sin", "que", "pago", "pague",
            "compra", "compre", "gasto", "gaste", "abono", "cuota", "me", "le", "se", "hoy", "ayer",
        )

        /** Desde movimientos ya guardados (los que no tienen descripcion o categoria se ignoran). */
        fun fromTransactions(transactions: List<FinanceTransaction>): CategoryHistoryLearner =
            CategoryHistoryLearner(transactions.mapNotNull { t ->
                val description = t.description ?: return@mapNotNull null
                val category = t.category ?: return@mapNotNull null
                Entry(description, category, t.movementType.isInflow)
            })

        /** La primera palabra de 3+ letras que no es de relleno ni un numero. */
        fun firstSignificantWord(words: List<String>): String? = words.firstOrNull { word ->
            word.swiftCount() >= 3 && word !in stopwords && !word.all { it.isDigit() }
        }
    }
}
