package app.monavi.features.insights

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import app.monavi.core.DateInterval
import app.monavi.core.L
import app.monavi.core.MonAviCalendar
import app.monavi.core.dividedBy
import app.monavi.core.i18n.tr
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.repo.TransactionsRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant

// Port de MonAvi/Features/Insights/SpendingInsightsViewModel.swift.

enum class SpendingPeriod(val raw: String) {
    THIS_MONTH("thisMonth"),
    LAST_3_MONTHS("last3Months");

    val displayName: String
        get() = when (this) {
            THIS_MONTH -> L("Este mes")
            LAST_3_MONTHS -> L("Últimos 3 meses")
        }
}

data class CategorySpend(val category: String, val total: BigDecimal, val previousTotal: BigDecimal) {
    /** null si no hay con qué comparar (categoría nueva este periodo). */
    val deltaPercent: BigDecimal?
        get() = if (previousTotal.signum() <= 0) null else (total - previousTotal).dividedBy(previousTotal) * BigDecimal(100)
}

/** Agrupa y compara (lógica pura, probada aparte). */
object SpendingInsightsMath {
    fun ranges(period: SpendingPeriod, now: Instant, calendar: MonAviCalendar = MonAviCalendar.current): Pair<DateInterval, DateInterval> {
        val startOfThisMonth = calendar.startOfMonth(now)
        return when (period) {
            SpendingPeriod.THIS_MONTH -> {
                val startOfLastMonth = calendar.addMonths(startOfThisMonth, -1)
                DateInterval(startOfThisMonth, now) to DateInterval(startOfLastMonth, startOfThisMonth)
            }
            SpendingPeriod.LAST_3_MONTHS -> {
                val start3 = calendar.addMonths(startOfThisMonth, -3)
                val start6 = calendar.addMonths(startOfThisMonth, -6)
                DateInterval(start3, now) to DateInterval(start6, start3)
            }
        }
    }

    fun categorySpends(
        transactions: List<FinanceTransaction>,
        period: SpendingPeriod,
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
    ): List<CategorySpend> {
        val (current, previous) = ranges(period, now, calendar)
        fun byCategory(range: DateInterval): Map<String, BigDecimal> = transactions
            .filter { it.movementType == MovementType.GASTO && range.contains(it.occurredAt) }
            .groupBy { it.category ?: "Otro" }
            .mapValues { (_, items) -> items.fold(BigDecimal.ZERO) { acc, t -> acc + t.amount.abs() } }
        val currentBy = byCategory(current)
        val previousBy = byCategory(previous)
        return (currentBy.keys + previousBy.keys).mapNotNull { category ->
            val total = currentBy[category] ?: BigDecimal.ZERO
            if (total.signum() <= 0) null else CategorySpend(category, total, previousBy[category] ?: BigDecimal.ZERO)
        }.sortedByDescending { it.total }
    }

    /** `.number.precision(.fractionLength(0))`. */
    fun wholeNumber(value: BigDecimal): String = value.setScale(0, RoundingMode.HALF_EVEN).toPlainString().let { if (it == "-0") "0" else it }

    fun deltaText(delta: BigDecimal): String = tr("%@%@%% vs anterior", if (delta.signum() >= 0) "+" else "", wholeNumber(delta))
}

class SpendingInsightsViewModel(
    private val fetch: suspend (String) -> List<FinanceTransaction> = { TransactionsRepository.fetchAll(it) },
    private val clock: () -> Instant = { Instant.now() },
) : ViewModel() {
    var period by mutableStateOf(SpendingPeriod.THIS_MONTH)
        private set
    var categorySpends by mutableStateOf<List<CategorySpend>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    private var allTransactions: List<FinanceTransaction> = emptyList()

    val totalSpend: BigDecimal get() = categorySpends.fold(BigDecimal.ZERO) { acc, c -> acc + c.total }

    val topCategories: List<CategorySpend> get() = categorySpends.sortedByDescending { it.total }.take(3)

    fun percent(item: CategorySpend): BigDecimal? {
        val total = totalSpend
        return if (total.signum() <= 0) null else item.total.dividedBy(total) * BigDecimal(100)
    }

    fun selectPeriod(value: SpendingPeriod) {
        period = value
        recompute()
    }

    suspend fun refresh(userId: String) {
        isLoading = true
        try {
            allTransactions = fetch(userId)
            recompute()
        } catch (e: Exception) {
            errorMessage = L("No se pudo cargar tus gastos: %@", e.localizedDescription())
        } finally {
            isLoading = false
        }
    }

    private fun recompute() {
        categorySpends = SpendingInsightsMath.categorySpends(allTransactions, period, clock())
    }
}
