package app.monavi.features.dashboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.monavi.core.KeyValueStore
import app.monavi.core.MonAviCalendar
import app.monavi.core.MonAviStores
import app.monavi.core.i18n.tr
import app.monavi.core.insights.FinancialHealthInputs
import app.monavi.core.savings.GoalPlanner
import app.monavi.core.savings.SavingsAutomation
import app.monavi.core.savings.SavingsAutomationMath
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.SavingsGoal
import app.monavi.features.insights.LocalCelebrationHostMounted
import app.monavi.features.insights.CelebrationCenter as SharedCelebrationCenter
import app.monavi.ui.components.CelebrationEvent
import app.monavi.ui.components.CelebrationHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant

/**
 * CelebrationCenter.swift: una fiesta a la vez para toda la app (meta, mes en presupuesto, misión).
 * Es la misma de `features/insights` (una sola fuente, como `CelebrationCenter.shared` de iOS).
 */
object CelebrationCenter {
    val event: CelebrationEvent? get() = SharedCelebrationCenter.event.value

    fun celebrate(event: CelebrationEvent) = SharedCelebrationCenter.celebrate(event)

    fun dismiss() = SharedCelebrationCenter.dismiss()
}

/** «Págate primero» pendiente: entró un ingreso y se propone apartar una parte. */
data class PayYourselfFirstOffer(val userId: String, val goal: SavingsGoal, val amount: BigDecimal, val income: BigDecimal)

/**
 * Core/SavingsAutomation.swift (la parte con estado): «Págate primero» y «Redondeo»
 * después de guardar un movimiento. Las cuentas viven en core (SavingsAutomationMath).
 */
class SavingsAutomationCenter(
    private val backend: DashboardBackend = RepositoryDashboardBackend,
    private val store: KeyValueStore = MonAviStores.standard,
    private val offerDelayMillis: Long = 700,
) {
    var offer by mutableStateOf<PayYourselfFirstOffer?>(null)

    val isPayYourselfFirstOn: Boolean get() = store.getBoolean(SavingsAutomation.PAY_YOURSELF_FIRST_KEY) ?: true
    val isRoundUpOn: Boolean get() = store.getBoolean(SavingsAutomation.ROUND_UP_KEY) == true

    fun pendingRoundUp(userId: String): BigDecimal =
        store.getString(SavingsAutomation.pendingKey(userId))?.toBigDecimalOrNull() ?: BigDecimal.ZERO

    private fun setPendingRoundUp(value: BigDecimal, userId: String) =
        store.putString(SavingsAutomation.pendingKey(userId), value.stripTrailingZeros().toPlainString())

    /** Se llama después de guardar un movimiento (TransactionsRepository.add en iOS). */
    fun didAdd(transaction: FinanceTransaction, scope: CoroutineScope) {
        when {
            transaction.movementType == MovementType.INGRESO && transaction.amount.signum() > 0 && isPayYourselfFirstOn -> {
                val amount = SavingsAutomationMath.payYourselfFirstAmount(transaction.amount) ?: return
                scope.launch { prepareOffer(transaction.userId, amount, transaction.amount) }
            }
            transaction.movementType == MovementType.GASTO && isRoundUpOn -> {
                val difference = SavingsAutomationMath.roundUpDifference(transaction.amount)
                if (difference.signum() <= 0) return
                val pending = pendingRoundUp(transaction.userId) + difference
                setPendingRoundUp(pending, transaction.userId)
                if (pending >= SavingsAutomationMath.roundUpFlushAmount) scope.launch { flushRoundUp(transaction.userId) }
            }
        }
    }

    internal suspend fun prepareOffer(userId: String, amount: BigDecimal, income: BigDecimal) {
        var proposed = amount
        // Lo que le cabe: si le queda poco libre o primero van sus deudas, se propone menos (o nada).
        val snapshot = runCatching { loadSnapshot(userId) }.getOrNull()
        if (snapshot != null) {
            val share = GoalPlanner.payYourselfFirstShare(snapshot)
            proposed = SavingsAutomationMath.payYourselfFirstAmount(income, share) ?: return
        }
        val goals = runCatching { backend.savingsGoals(userId) }.getOrNull() ?: return
        val goal = SavingsAutomation.suggestedGoal(goals, userId) ?: return
        // Que la hoja del ingreso termine de cerrarse antes de preguntar.
        delay(offerDelayMillis)
        offer = PayYourselfFirstOffer(userId, goal, proposed, income)
    }

    private suspend fun loadSnapshot(userId: String): app.monavi.core.FinancialSnapshot {
        val calendar = MonAviCalendar.current
        val now = Instant.now()
        val recurring = backend.recurring(userId)
        val debts = backend.debts(userId)
        val accounts = backend.accounts(userId)
        val transactions = backend.fetchSince(userId, calendar.addDays(now, -92), 3000)
        val bits = backend.healthBits(userId)
        return FinancialHealthInputs.snapshot(
            recurring = recurring, debts = debts, accounts = accounts, transactions = transactions,
            firstGoal = bits?.shortTermGoals?.firstOrNull(), hasVariableIncome = bits?.hasVariableIncome ?: false, now = now,
        )
    }

    /** «Apartar»: un toque y queda en la meta. */
    suspend fun accept(offer: PayYourselfFirstOffer) {
        this.offer = null
        val goals = runCatching { backend.savingsGoals(offer.userId) }.getOrDefault(emptyList())
        val goal = goals.firstOrNull { it.id == offer.goal.id } ?: offer.goal
        try {
            backend.contribute(goal, offer.amount, offer.userId)
            if (CelebrationCenter.event == null) {
                CelebrationCenter.celebrate(
                    CelebrationEvent(
                        emoji = "💪",
                        title = tr("¡Te pagaste primero!"),
                        message = tr("Apartaste %@ para «%@» antes de gastar. Así se construye el ahorro.", money(offer.amount), goal.name),
                    )
                )
            }
        } catch (_: Exception) {
            // Sin conexión o error: no se pierde nada, solo no se aparta.
        }
    }

    fun decline() {
        offer = null
    }

    fun neverAskAgain() {
        offer = null
        store.putBoolean(SavingsAutomation.PAY_YOURSELF_FIRST_KEY, false)
    }

    /** Aporta lo juntado del redondeo a su meta (o a la sugerida). */
    suspend fun flushRoundUp(userId: String) {
        val pending = pendingRoundUp(userId)
        if (pending.signum() <= 0) return
        val goals = runCatching { backend.savingsGoals(userId) }.getOrNull() ?: return
        val chosen = store.getString(SavingsAutomation.ROUND_UP_GOAL_KEY)
        val goal = goals.firstOrNull { it.id.equals(chosen, ignoreCase = true) } ?: SavingsAutomation.suggestedGoal(goals, userId) ?: return
        // Se descuenta antes de aportar para no aportar dos veces.
        setPendingRoundUp(BigDecimal.ZERO, userId)
        try {
            backend.contribute(goal, pending, userId)
        } catch (_: Exception) {
            setPendingRoundUp(pendingRoundUp(userId) + pending, userId)
        }
    }

    /** Texto del aviso: menos del 10 % es lo que le cabe con sus pagos fijos y deudas. */
    fun message(offer: PayYourselfFirstOffer): String {
        val tenPercent = SavingsAutomationMath.payYourselfFirstAmount(offer.income) ?: BigDecimal.ZERO
        return if (offer.amount < tenPercent) {
            tr("Entraron %@. Aparta %@ para «%@»: es lo que te cabe hoy con tus pagos fijos y deudas.", money(offer.income), money(offer.amount), offer.goal.name)
        } else {
            tr("Entraron %@. Aparta el 10%% para «%@» antes de gastarlo.", money(offer.income), offer.goal.name)
        }
    }

    companion object {
        /** Una para toda la app, como `SavingsAutomation.shared`. */
        val shared by lazy { SavingsAutomationCenter() }
    }
}

/**
 * Lo que RootView.swift pone encima de todo: las fiestas (CelebrationCenter) y el
 * aviso «¿Te pagas primero?». Envuelve el contenido de la app; `MainScreen` lo monta una vez.
 * Si ya hay uno más arriba ([LocalCelebrationHostMounted]), solo dibuja `content`.
 */
@Composable
fun AppOverlays(
    automation: SavingsAutomationCenter = SavingsAutomationCenter.shared,
    showPayYourselfFirst: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (LocalCelebrationHostMounted.current) {
        content()
        return
    }
    val scope = rememberCoroutineScope()
    val event by SharedCelebrationCenter.event.collectAsState()
    CelebrationHost(event = event, onDismiss = CelebrationCenter::dismiss) {
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalCelebrationHostMounted provides true) { content() }
        }
    }
    val offer = automation.offer
    if (offer != null && showPayYourselfFirst) {
        PayYourselfFirstAlert(
            offer = offer,
            message = automation.message(offer),
            onAccept = { scope.launch { automation.accept(offer) } },
            onLater = automation::decline,
            onNever = automation::neverAskAgain,
        )
    }
}

@Composable
internal fun PayYourselfFirstAlert(offer: PayYourselfFirstOffer, message: String, onAccept: () -> Unit, onLater: () -> Unit, onNever: () -> Unit) {
    DashboardAlert(
        title = tr("¿Te pagas primero?"),
        message = message,
        buttons = listOf(
            DialogButton(tr("Apartar %@", money(offer.amount)), onClick = onAccept),
            DialogButton(tr("Ahora no"), cancel = true, onClick = onLater),
            DialogButton(tr("No volver a preguntar"), onClick = onNever),
        ),
        onDismissRequest = onLater,
    )
}
