package app.monavi.features.bankalerts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import app.monavi.core.bankalerts.DetectedMovement
import app.monavi.data.Backend
import app.monavi.data.model.Account
import app.monavi.system.bankalerts.DetectedMovementActions
import app.monavi.system.bankalerts.DetectedMovementRules
import app.monavi.ui.main.AppLinks
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pantallas dentro de "Movimientos del banco" (los `NavigationLink` de iOS). */
private enum class BankAlertsRoute { Guide, Pending, Cards }

/**
 * Lo que abre Ajustes > "Movimientos del banco, solos": la guía, "Por
 * confirmar" y "Tus tarjetas", con su propia pila (animación lateral, atrás
 * con el botón o el sistema) y la hoja de revisión.
 */
@Composable
fun BankAlertsEntry(onBack: () -> Unit) {
    var stackText by rememberSaveable { mutableStateOf(BankAlertsRoute.Guide.name) }
    val stack = stackText.split("/").map { BankAlertsRoute.valueOf(it) }
    fun push(route: BankAlertsRoute) { stackText = (stack + route).joinToString("/") { it.name } }
    fun pop() { if (stack.size > 1) stackText = stack.dropLast(1).joinToString("/") { it.name } else onBack() }
    val review = rememberReviewQueue()

    AnimatedContent(
        targetState = stack,
        transitionSpec = {
            val spec = tween<IntOffset>(350)
            if (targetState.size >= initialState.size) {
                slideInHorizontally(spec) { it } togetherWith slideOutHorizontally(spec) { -it / 3 }
            } else {
                slideInHorizontally(spec) { -it / 3 } togetherWith slideOutHorizontally(spec) { it }
            }
        },
        label = "bankAlertsStack",
        modifier = Modifier.fillMaxSize(),
    ) { current ->
        Box(Modifier.fillMaxSize()) {
            when (current.last()) {
                BankAlertsRoute.Guide -> BankAlertsScreen(
                    onBack = ::pop,
                    onOpenPending = { push(BankAlertsRoute.Pending) },
                    onOpenCards = { push(BankAlertsRoute.Cards) },
                )
                BankAlertsRoute.Pending -> DetectedMovementsScreen(onBack = ::pop, onReview = review::open)
                BankAlertsRoute.Cards -> WalletCardLinksScreen(onBack = ::pop)
            }
        }
    }
    review.Sheet()
}

/**
 * La hoja de revisión con la cola de iOS ("1 de 2"): al registrar o descartar
 * uno, se abre el siguiente por confirmar.
 */
internal class ReviewQueue {
    var reviewing by mutableStateOf<DetectedMovement?>(null)
    var finished by mutableIntStateOf(0)

    fun open(movement: DetectedMovement) { reviewing = movement }

    @Composable
    fun Sheet() {
        val pending = rememberPendingMovements()
        reviewing?.let { movement ->
            val index = pending.indexOfFirst { it.id == movement.id }
            DetectedMovementReviewSheet(
                movement = movement,
                position = if (index >= 0) index + 1 else null,
                total = pending.size,
                onDone = {
                    reviewing = null
                    finished++
                },
                onClose = { reviewing = null },
            )
        }
        // "1 de 2": al terminar uno se abre el siguiente.
        LaunchedEffect(finished) {
            if (finished == 0) return@LaunchedEffect
            delay(600)
            if (reviewing == null) DetectedMovementActions.store.pending.firstOrNull()?.let { reviewing = it }
        }
    }
}

@Composable
internal fun rememberReviewQueue(): ReviewQueue = remember { ReviewQueue() }

/**
 * Hoy: "Movimientos detectados · por confirmar" (DetectedMovementsCard en
 * DayJournalView de iOS). "Registrar" usa la cuenta y la categoría sugeridas;
 * si falta algo, abre la revisión. No sale si no hay nada.
 */
@Composable
fun DetectedMovementsTodayCard(accounts: List<Account>, onRegistered: suspend (userId: String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pending = rememberPendingMovements()
    val queue = rememberReviewQueue()
    if (pending.isNotEmpty()) {
        DetectedMovementsCard(
            pending = pending,
            onReview = queue::open,
            onQuickRegister = { movement ->
                val userId = Backend.userId
                val accountId = DetectedMovementActions.suggestedAccountId(movement, accounts)
                if (userId == null || accountId == null) {
                    queue.open(movement)
                } else {
                    scope.launch {
                        runCatching {
                            DetectedMovementActions.register(
                                context, movement, userId, accountId,
                                category = DetectedMovementRules.suggestedCategory(movement), description = null, rememberCard = false,
                            )
                        }.onSuccess { onRegistered(userId) }.onFailure { queue.open(movement) }
                    }
                }
            },
            onDismiss = { DetectedMovementActions.dismiss(context, it.id) },
        )
    }
    // Al registrar desde la revisión, Hoy también se actualiza.
    LaunchedEffect(queue.finished) {
        if (queue.finished > 0) Backend.userId?.let { onRegistered(it) }
    }
    queue.Sheet()
}

/**
 * Para la pantalla principal (MainScreen): abre la revisión cuando se toca la
 * notificación «Pago detectado» (monavi://detected?id=…), como
 * `openDetectedMovement` de DayJournalView en iOS. Revisa al recibir el enlace
 * y al volver a la app.
 */
@Composable
fun DetectedMovementsHost() {
    val router = AppLinks.router
    val revision = AppLinks.revision
    val queue = rememberReviewQueue()

    fun presentPending() {
        val id = router.detectedMovementToReview ?: return
        router.detectedMovementToReview = null
        DetectedMovementActions.store.movement(id)?.let { queue.open(it) }
            ?: DetectedMovementActions.store.pending.firstOrNull { it.id.equals(id, ignoreCase = true) }?.let { queue.open(it) }
    }

    LaunchedEffect(revision) { presentPending() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                DetectedMovementActions.notifyChanged()
                presentPending()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    queue.Sheet()
}
