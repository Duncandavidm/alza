package app.monavi.system.widgets

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.updateAll
import app.monavi.core.MonAviCalendar
import app.monavi.data.Backend
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.repo.TransactionsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException

/**
 * `DayWidgetUpdater` + `WidgetCenter.shared.reloadTimelines` de iOS: la app arma los snapshots
 * (con lo que ya tiene o pidiendo los movimientos del mes) y le pide a Glance que redibuje.
 *
 * Sin [install] (pruebas en la JVM) no hace nada: así los `WidgetRefresher.refresh()` de las
 * pantallas siguen siendo seguros en cualquier prueba.
 */
object MonAviWidgets {
    @Volatile private var appContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var dayJob: Job? = null

    /** Cambia cada vez que se escribe un snapshot: los widgets abiertos vuelven a leer. */
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision

    /** Movimientos del mes (iOS: `fetchSince(userId:date:monthStart, limit: 1500)`). */
    @Volatile var fetchMonth: suspend (userId: String, since: Instant) -> List<FinanceTransaction> =
        { userId, since -> TransactionsRepository.fetchSince(userId, since, limit = 1500) }

    /** La cuenta con sesión abierta. */
    @Volatile var currentUserId: () -> String? = { Backend.userId }

    /** Desde `MonAviApp.onCreate`. */
    fun install(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * `DayWidgetUpdater.refresh(userId:)`: vuelve a armar "Tu día" con los movimientos del mes.
     * Hoy lo llama al recargarse, al anotar, corregir y eliminar; varias llamadas seguidas se
     * juntan en una sola consulta.
     */
    fun refreshDay() {
        val context = appContext ?: return
        synchronized(this) {
            dayJob?.cancel()
            dayJob = scope.launch {
                delay(DEBOUNCE_MS)
                val userId = runCatching { currentUserId() }.getOrNull() ?: return@launch
                refreshDayNow(context, userId)
            }
        }
    }

    /** Arma y guarda el snapshot de "Tu día" ya mismo. */
    suspend fun refreshDayNow(
        context: Context,
        userId: String,
        now: Instant = Instant.now(),
        calendar: MonAviCalendar = MonAviCalendar.current,
    ) {
        val transactions = try {
            fetchMonth(userId, calendar.startOfMonth(now))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return // Sin red: el widget se queda con lo último que supo.
        }
        // Cerró sesión mientras llegaban los datos: no se escribe la cuenta anterior.
        if (runCatching { currentUserId() }.getOrNull() != userId) return
        WidgetSnapshotStore.from(context).saveDay(DayWidgetSnapshot.build(transactions, now, calendar))
        reload(context, DayWidget())
    }

    /** `BudgetsViewModel.publishWidgetSnapshot()`: lo que ya cargó Presupuestos (o Hoy). */
    fun publishBudgets(progresses: List<BudgetProgress>) {
        val context = appContext ?: return
        WidgetSnapshotStore.from(context).saveBudgets(BudgetWidgetSnapshot.build(progresses))
        scope.launch { reload(context, BudgetWidget()) }
    }

    /** El ojo de "Tu día" cambió: se redibujan todos los "Tu día" puestos. */
    suspend fun amountsVisibilityChanged(context: Context) {
        reload(context, DayWidget())
    }

    /** Al cerrar sesión, eliminar la cuenta o empezar de cero (`DayWidgetSnapshot.clear()` + `BudgetWidgetSnapshot.clear()`). */
    fun clear() {
        val context = appContext ?: return
        synchronized(this) { dayJob?.cancel() }
        WidgetSnapshotStore.from(context).clear()
        reloadAll()
    }

    /**
     * `WidgetCenter.shared.reloadAllTimelines()` (p. ej. al cambiar de país y de moneda, o de
     * idioma: los textos de los widgets salen en el idioma de la app).
     */
    fun reloadAll() {
        val context = appContext ?: return
        scope.launch {
            reload(context, DayWidget())
            reload(context, BudgetWidget())
            reload(context, InvoiceScanWidget())
        }
    }

    private suspend fun reload(context: Context, widget: GlanceAppWidget) {
        _revision.update { it + 1 }
        try {
            widget.updateAll(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Sin widgets puestos o el launcher no responde: se dibuja en la próxima actualización.
        }
    }

    private const val DEBOUNCE_MS = 400L
}
