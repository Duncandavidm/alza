package app.monavi.system.bankalerts

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * El equivalente Android de la automatización de Atajos de iOS
 * (DetectBankMovementIntent): recibe las notificaciones del teléfono y lee
 * SOLO las de las apps de [BankAppAllowlist] que la persona dejó encendidas.
 * Las demás se descartan sin abrir su contenido.
 *
 * El texto se lee en memoria con BankAlertParser (o el lector de la
 * billetera) y se olvida: solo se guarda el movimiento leído (monto,
 * comercio, últimos 4 dígitos) y una huella SHA-256 para no contarlo dos
 * veces. Nada se sube al servidor hasta que la persona confirma (o, con la
 * billetera, hasta que se anota solo si así lo eligió).
 */
class BankNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val packageName = sbn.packageName ?: return
        // 1. Lista de apps permitidas: lo primero, antes de mirar el contenido.
        if (packageName == applicationContext.packageName) return
        val prefs = BankAlertsPrefs()
        if (!prefs.isListening(packageName)) return

        val notification = sbn.notification ?: return
        // Resúmenes de grupo y avisos fijos (descargas, "sincronizando…") no son movimientos.
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (sbn.isOngoing) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val postedAtMillis = notification.`when`.takeIf { it > 0 } ?: sbn.postTime
        val read = BankNotification(packageName, title, text, bigText, Instant.ofEpochMilli(postedAtMillis))
        if (read.combinedText.isEmpty()) return

        // 2. Repetidos: Android vuelve a entregar la misma notificación cuando la app la actualiza.
        if (!prefs.markSeen(packageName, postedAtMillis, read.combinedText)) return

        // 3. ¿Es un movimiento? (en el teléfono; si no lo es, no queda nada guardado).
        val movement = BankNotificationReader.read(read, prefs, sourceLabel = appLabel(this, packageName)) ?: return
        val app = applicationContext
        BankAlertsScope.launch { DetectedMovementActions.detect(app, movement) }
    }

    companion object {
        /** ¿La persona le dio a MonAvi el acceso a las notificaciones? */
        fun isEnabled(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        /**
         * Abre la pantalla del sistema "Acceso a notificaciones" (la lista); si el
         * teléfono no la tiene, el detalle de MonAvi. Solo la persona puede activarlo.
         */
        fun openSettings(context: Context): Boolean {
            val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            val detail = if (Build.VERSION.SDK_INT >= 30) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(context, BankNotificationListener::class.java).flattenToString(),
                )
            } else {
                null
            }
            return listOfNotNull(list, detail).any { intent ->
                runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            }
        }

        /** El nombre visible de una app permitida (null si no está instalada). */
        fun appLabel(context: Context, packageName: String): String? = runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= 33) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        }.getOrNull()
    }
}
