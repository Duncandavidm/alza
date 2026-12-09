package app.monavi.system.reminders

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.monavi.core.AccountTransferRequest
import app.monavi.core.CardPaymentRequest
import app.monavi.core.NotificationDestination
import app.monavi.data.Backend
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.repo.TransactionsRepository
import app.monavi.features.dashboard.AccountTransferSheet
import app.monavi.features.dashboard.RepositoryDashboardBackend
import app.monavi.features.debts.QuickDebtPaymentSheet
import app.monavi.features.dgi.DgiScanEntry
import app.monavi.features.rewards.MyRedemptionsEntry
import app.monavi.features.rewards.PointsEntry
import app.monavi.features.rewards.RewardsEntry
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.SettingsKeys
import app.monavi.features.settings.SettingsPreferences
import app.monavi.ui.LocalAppState
import app.monavi.ui.main.AppLinks

/**
 * Toque en un aviso local → la pantalla que corresponde (`NotificationPresenter.didReceive` →
 * `NotificationRouter.open` de iOS). MainActivity (singleTask) llama a [handle] desde `onCreate`
 * y `onNewIntent`; el destino espera en [AppLinks] hasta que la app con sesión lo muestre.
 */
object ReminderIntents {
    /** true si [intent] venía de un aviso local (ya atendido). */
    fun handle(intent: Intent?): Boolean {
        if (intent?.action != ReminderNotifier.ACTION_OPEN) return false
        val bundle = intent.getBundleExtra(ReminderNotifier.EXTRA_USER_INFO)
        val userInfo = bundle?.keySet()?.associateWith { bundle.getString(it) }.orEmpty()
        AppLinks.openNotification(intent.getStringExtra(ReminderNotifier.EXTRA_SCREEN), userInfo)
        return true
    }
}

/**
 * Lo que DashboardTabView de iOS hace con los avisos: pedir el permiso una sola vez al entrar
 * con sesión (`ReminderScheduler.requestPermissionIfNeeded`) y abrir encima lo que pidió el aviso
 * tocado: pagar la tarjeta, pasar el ahorro a otra cuenta, escanear la factura de ese gasto o
 * Puntos / Premios / Mis canjes. Se monta una vez en `MainScreen`.
 */
@Composable
fun ReminderHost() {
    NotificationPermissionRequest()
    NotificationDestinationsHost()
}

/** Android 13+: el permiso de notificaciones se pide una vez, como iOS al entrar a la app. */
@Composable
private fun NotificationPermissionRequest() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val prefs = remember(context) { SettingsPreferences(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        prefs.putBool(SettingsKeys.NOTIFICATIONS_PERMISSION_ASKED, true)
        if (it) ReminderSystem.requestRefresh(context, force = true)
    }
    LaunchedEffect(Unit) {
        val asked = prefs.bool(SettingsKeys.NOTIFICATIONS_PERMISSION_ASKED, false)
        if (!asked && !ReminderNotifier.canPost(context)) {
            runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}

@Composable
private fun NotificationDestinationsHost() {
    val router = AppLinks.router
    val revision = AppLinks.revision
    val userId = LocalAppState.current?.currentUserId ?: runCatching { Backend.userId }.getOrNull()
    var destination by remember { mutableStateOf<NotificationDestination?>(null) }
    var cardPayment by remember { mutableStateOf<CardPaymentRequest?>(null) }
    var accountTransfer by remember { mutableStateOf<AccountTransferRequest?>(null) }
    var scanFor by remember { mutableStateOf<FinanceTransaction?>(null) }

    LaunchedEffect(revision) {
        router.destination?.let { destination = it; router.destination = null }
        router.cardPayment?.let { cardPayment = it; router.cardPayment = null }
        router.accountTransfer?.let { accountTransfer = it; router.accountTransfer = null }
        // «Escanea la factura de este pago»: la cámara unida a ESE gasto. Si ya tiene factura,
        // nada; si ya no existe, la cámara sola (DayJournalView.openReceiptScan de iOS).
        router.receiptScanTransactionId?.let { id ->
            router.receiptScanTransactionId = null
            val transaction = runCatching { TransactionsRepository.fetch(id) }.getOrNull()
            when {
                transaction == null -> AppLinks.requestScan()
                !transaction.isFromInvoice -> scanFor = transaction
            }
        }
    }

    destination?.let { current ->
        val close = { destination = null }
        IosSheet(onDismissRequest = close) {
            when (current) {
                NotificationDestination.POINTS -> PointsEntry(onBack = close)
                NotificationDestination.REWARDS -> RewardsEntry(onBack = close)
                NotificationDestination.REDEMPTIONS -> MyRedemptionsEntry(onBack = close)
            }
        }
    }

    // "Hoy vence tu tarjeta": el pago de esa tarjeta.
    cardPayment?.let { request ->
        key(request.id) {
            QuickDebtPaymentSheet(onDismiss = { cardPayment = null }, preselectedDebtId = request.debtId)
        }
    }

    // "¿Ya está disponible tu dinero?" > "Sí, pasarlo a otra cuenta".
    val transfer = accountTransfer
    if (transfer != null && userId != null) {
        key(transfer.id) {
            AccountTransferSheet(
                userId = userId,
                backend = RepositoryDashboardBackend,
                preselectedSourceId = transfer.sourceAccountId,
                onDone = { accountTransfer = null },
                onDismiss = { accountTransfer = null },
            )
        }
    }

    scanFor?.let { transaction ->
        key(transaction.id) {
            DgiScanEntry(linkTo = transaction, onFinished = { scanFor = null })
        }
    }
}
