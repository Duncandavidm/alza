package app.monavi.system.bankalerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Botones de la notificación «Pago detectado» que no abren la app
 * (`registerAction` y `dismissAction` de iOS). No exportado: solo lo llaman
 * los PendingIntent de [BankAlertNotifications].
 */
class DetectedMovementActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(BankAlertNotifications.EXTRA_ID) ?: return
        val app = context.applicationContext
        when (intent.action) {
            BankAlertNotifications.ACTION_DISMISS -> DetectedMovementActions.dismiss(app, id)
            BankAlertNotifications.ACTION_REGISTER -> {
                // Guardar necesita la red: goAsync mantiene vivo el receptor hasta terminar.
                val pending = goAsync()
                BankAlertsScope.launch {
                    try {
                        DetectedMovementActions.registerFromNotification(app, id)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}

/** Corrutinas del servicio y del receptor (viven lo que el proceso). */
internal val BankAlertsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
