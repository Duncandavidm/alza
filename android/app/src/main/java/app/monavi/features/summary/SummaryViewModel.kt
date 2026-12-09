package app.monavi.features.summary

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.L
import app.monavi.core.MonAviCalendar
import app.monavi.core.summary.SummaryBucket
import app.monavi.core.summary.SummaryCalculator
import app.monavi.core.summary.SummaryCategoryTotal
import app.monavi.core.summary.SummaryKind
import app.monavi.core.summary.SummaryPeriod
import app.monavi.core.summary.SummarySnapshot
import app.monavi.core.sumOfDecimal
import app.monavi.data.model.Account
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.TransactionsRepository
import java.math.BigDecimal
import java.time.Instant
import app.monavi.core.i18n.AppLanguage

// Port de MonAvi/Features/Summary/SummaryViewModel.swift (+ la lógica de pantalla de SummaryView).

/** Torta o barras (`SummaryChartMode`). */
enum class SummaryChartMode { DONUT, BARS }

/** De dónde salen los datos del Resumen (falso en pruebas y capturas). */
interface SummaryBackend {
    suspend fun transactions(userId: String): List<FinanceTransaction>
    suspend fun accounts(userId: String): List<Account>
    suspend fun delete(transaction: FinanceTransaction)

    object Supabase : SummaryBackend {
        override suspend fun transactions(userId: String) = TransactionsRepository.fetchAll(userId)
        override suspend fun accounts(userId: String) = AccountsRepository.fetchAll(userId)
        override suspend fun delete(transaction: FinanceTransaction) = TransactionsRepository.delete(transaction)
    }
}

/**
 * `SummaryViewModel`: tipo, periodo, desplazamiento y cuenta; recalcula el snapshot con
 * `core.summary.SummaryCalculator` cada vez que cambia algo.
 */
class SummaryViewModel(
    private val backend: SummaryBackend = SummaryBackend.Supabase,
    private val calculator: () -> SummaryCalculator = { SummaryCalculator() },
) {
    var kind by mutableStateOf(SummaryKind.EXPENSES)
        private set
    var period by mutableStateOf(SummaryPeriod.MONTH)
        private set
    var offset by mutableIntStateOf(0)
        private set
    /** null = todas las cuentas. */
    var accountId by mutableStateOf<String?>(null)
        private set
    var snapshot by mutableStateOf<SummarySnapshot?>(null)
        private set
    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    private var allTransactions: List<FinanceTransaction> = emptyList()

    val canGoForward: Boolean get() = offset < 0

    fun updateKind(value: SummaryKind) {
        kind = value
        recompute()
    }

    /** Al cambiar de periodo se vuelve al actual (offset 0). */
    fun updatePeriod(value: SummaryPeriod) {
        period = value
        offset = 0
        recompute()
    }

    fun updateAccount(value: String?) {
        accountId = value
        recompute()
    }

    fun goBack() {
        offset -= 1
        recompute()
    }

    fun goForward() {
        if (!canGoForward) return
        offset += 1
        recompute()
    }

    /** Para pruebas y capturas: datos ya cargados. */
    fun load(transactions: List<FinanceTransaction>, accounts: List<Account> = emptyList()) {
        allTransactions = transactions
        this.accounts = accounts
        recompute()
    }

    /** `reload()` de SummaryView: los movimientos (viewModel) y las cuentas (journalViewModel). */
    suspend fun refresh(userId: String) {
        isLoading = true
        try {
            allTransactions = backend.transactions(userId)
            recompute()
        } catch (e: Exception) {
            errorMessage = L("No se pudo cargar tu resumen: %@", e.localizedMessage ?: e.toString())
        } finally {
            isLoading = false
        }
        runCatching { backend.accounts(userId) }.onSuccess { accounts = it }
    }

    /** `delete(_:)` de SummaryView (vía DayJournalViewModel.deleteTransaction) y recarga. */
    suspend fun delete(transaction: FinanceTransaction, userId: String?) {
        try {
            backend.delete(transaction)
        } catch (e: Exception) {
            errorMessage = L("No se pudo eliminar: %@", e.localizedMessage ?: e.toString())
        }
        if (userId != null) refresh(userId)
    }

    private fun recompute() {
        snapshot = calculator().snapshot(allTransactions, kind, period, offset, accountId)
    }
}

/** El encabezado grande (etiqueta, monto y variación). */
data class SummaryHeadline(val label: String, val amount: BigDecimal, val delta: BigDecimal?, val deltaLabel: String)

/** Un día de la lista de movimientos (modo barras). */
data class SummaryDayGroup(val day: Instant, val transactions: List<FinanceTransaction>, val total: BigDecimal)

/** Lógica pura de SummaryView (sin UI). */
object SummaryLogic {

    /** `headlineContent`: barra elegida, rebanada elegida o el total del periodo. */
    fun headline(
        snapshot: SummarySnapshot?,
        mode: SummaryChartMode,
        activeBucketLabel: String?,
        selectedCategoryKey: String?,
        calculator: SummaryCalculator = SummaryCalculator(),
    ): SummaryHeadline {
        if (snapshot == null) return SummaryHeadline(" ", BigDecimal.ZERO, null, "")
        if (mode == SummaryChartMode.BARS && activeBucketLabel != null) {
            val bucket = snapshot.buckets.firstOrNull { it.label == activeBucketLabel }
            if (bucket != null) {
                return SummaryHeadline(calculator.selectionTitle(bucket.interval, snapshot.period), bucket.total, null, "")
            }
        }
        if (mode == SummaryChartMode.DONUT && selectedCategoryKey != null) {
            val item = snapshot.categories.firstOrNull { it.key == selectedCategoryKey }
            if (item != null) {
                return SummaryHeadline("${item.emoji} ${item.key}", item.total, item.deltaPercent, snapshot.comparisonLabel)
            }
        }
        return SummaryHeadline(
            label = if (snapshot.kind == SummaryKind.EXPENSES) L("Gastaste") else L("Recibiste"),
            amount = snapshot.total,
            delta = snapshot.deltaPercent,
            deltaLabel = snapshot.comparisonLabel,
        )
    }

    /** Con muchas barras (días del mes) se muestra una etiqueta cada tanto. */
    fun axisLabels(buckets: List<SummaryBucket>): List<String> {
        if (buckets.size <= 7) return buckets.map { it.label }
        val step = if (buckets.size > 20) 7 else if (buckets.size > 10) 3 else 2
        return buckets.filterIndexed { index, _ -> index % step == 0 }.map { it.label }
    }

    /** La rebanada que cae en `value` (acumulado de los totales, como `chartAngleSelection`). */
    fun categoryKey(categories: List<SummaryCategoryTotal>, value: Double): String? {
        var cumulative = 0.0
        for (item in categories) {
            cumulative += item.total.toDouble()
            if (value <= cumulative) return item.key
        }
        return categories.lastOrNull()?.key
    }

    /** Movimientos (máx. 300) agrupados por día, del más reciente; filtrados por la barra fijada. */
    fun dayGroups(snapshot: SummarySnapshot, pinnedBucketLabel: String?, calendar: MonAviCalendar = MonAviCalendar.current): List<SummaryDayGroup> {
        var items = snapshot.transactions
        if (pinnedBucketLabel != null) {
            val bucket = snapshot.buckets.firstOrNull { it.label == pinnedBucketLabel }
            if (bucket != null) {
                items = items.filter { it.occurredAt >= bucket.interval.start && it.occurredAt < bucket.interval.end }
            }
        }
        return items.take(300)
            .groupBy { calendar.startOfDay(it.occurredAt) }
            .map { (day, list) ->
                SummaryDayGroup(day, list.sortedByDescending { it.occurredAt }, list.sumOfDecimal { it.amount.abs() })
            }
            .sortedByDescending { it.day }
    }

    /** `money(_:)`: sin centavos desde 1,000. */
    fun money(value: BigDecimal): String {
        val country = app.monavi.core.AppCountry.current
        val decimals = if (value.abs() >= BigDecimal(1000)) 0 else country.fractionDigits
        return app.monavi.core.MoneyFormat.format(value, country, decimals, decimals)
    }

    /** `.number.notation(.compactName).precision(.fractionLength(0...1))`: "850", "1.5 mil", "2 M" (en inglés "1.5K", "2M"). */
    fun compact(value: Double): String {
        val magnitude = kotlin.math.abs(value)
        val english = AppLanguage.current == AppLanguage.ENGLISH
        val (scaled, suffix) = when {
            magnitude >= 1_000_000_000 -> value / 1_000_000 to (if (english) "M" else " M")
            magnitude >= 1_000_000 -> value / 1_000_000 to (if (english) "M" else " M")
            magnitude >= 1_000 -> value / 1_000 to (if (english) "K" else " mil")
            else -> value to ""
        }
        val rounded = BigDecimal(scaled).setScale(1, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros()
        val text = if (rounded.signum() == 0) "0" else rounded.toPlainString()
        return text + suffix
    }

    /** Porcentaje con 0 decimales ("12"). */
    fun percent0(value: BigDecimal): String = value.abs().setScale(0, java.math.RoundingMode.HALF_EVEN).toPlainString()

    /** Porcentaje con 1 decimal ("12.5"). */
    fun percent1(value: BigDecimal): String = value.setScale(1, java.math.RoundingMode.HALF_EVEN).toPlainString()

    /** Marcas del eje Y (`AxisMarks(values: .automatic(desiredCount: 3))`): 0, paso "bonito"... hasta cubrir el máximo. */
    fun yTicks(maxValue: Double, desiredCount: Int = 3): List<Double> {
        if (maxValue <= 0) return listOf(0.0)
        val rawStep = maxValue / desiredCount
        val magnitude = Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(rawStep)))
        val residual = rawStep / magnitude
        val nice = when {
            residual <= 1.0 -> 1.0
            residual <= 2.0 -> 2.0
            residual <= 2.5 -> 2.5
            residual <= 5.0 -> 5.0
            else -> 10.0
        } * magnitude
        val count = kotlin.math.ceil(maxValue / nice - 1e-9).toInt().coerceAtLeast(1)
        return (0..count).map { it * nice }
    }
}
